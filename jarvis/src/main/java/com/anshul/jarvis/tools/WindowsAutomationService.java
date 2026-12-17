
package com.anshul.jarvis.tools;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.TimeUnit;

@Service
public class WindowsAutomationService {

    public String inspectWindow(String windowTitle) {

        String encodedTitle = Base64.getEncoder().encodeToString(
                windowTitle.getBytes(StandardCharsets.UTF_8)
        );

        String script = """
            $ErrorActionPreference = 'Stop'

            Add-Type -AssemblyName UIAutomationClient
            Add-Type -AssemblyName UIAutomationTypes

            $title = [System.Text.Encoding]::UTF8.GetString(
                [System.Convert]::FromBase64String('%s')
            )

            $root = [System.Windows.Automation.AutomationElement]::RootElement

            $windows = $root.FindAll(
                [System.Windows.Automation.TreeScope]::Children,
                [System.Windows.Automation.Condition]::TrueCondition
            )

            $window = $null

            foreach ($item in $windows) {
                if ($item.Current.Name -like "*$title*") {
                    $window = $item
                    break
                }
            }

            if ($null -eq $window) {
                throw "Window not found: $title"
            }

            $elements = $window.FindAll(
                [System.Windows.Automation.TreeScope]::Descendants,
                [System.Windows.Automation.Condition]::TrueCondition
            )

            $controls = @()
            $limit = [Math]::Min($elements.Count, 100)

            for ($i = 0; $i -lt $limit; $i++) {
                $element = $elements.Item($i)

                try {
                    $rect = $element.Current.BoundingRectangle

                    $patterns = @(
                             $element.GetSupportedPatterns() |
                             ForEach-Object { $_.ProgrammaticName }
                         )
                
                         $controls += [PSCustomObject]@{
                             Name = $element.Current.Name
                             AutomationId = $element.Current.AutomationId
                             ControlType = $element.Current.ControlType.ProgrammaticName
                
                             IsEnabled = $element.Current.IsEnabled
                             IsKeyboardFocusable = $element.Current.IsKeyboardFocusable
                             IsOffscreen = $element.Current.IsOffscreen
                
                             SupportsValuePattern = ($patterns -contains "ValuePattern")
                             SupportsTextPattern = ($patterns -contains "TextPattern")
                             SupportsInvokePattern = ($patterns -contains "InvokePattern")
                
                             SupportedPatterns = $patterns
                
                             X = [Math]::Round($rect.X)
                             Y = [Math]::Round($rect.Y)
                             Width = [Math]::Round($rect.Width)
                             Height = [Math]::Round($rect.Height)
                         }
                }
                catch {
                    continue
                }
            }

            $result = [PSCustomObject]@{
                WindowTitle = $window.Current.Name
                ProcessId = $window.Current.ProcessId
                TotalControlsFound = $elements.Count
                Controls = $controls
            }

            ConvertTo-Json -InputObject $result -Depth 5 -Compress
            """.formatted(encodedTitle);

        try {
            String encodedScript = Base64.getEncoder().encodeToString(
                    script.getBytes(StandardCharsets.UTF_16LE)
            );

            ProcessBuilder builder = new ProcessBuilder(
                    "powershell.exe",
                    "-NoProfile",
                    "-NonInteractive",
                    "-EncodedCommand",
                    encodedScript
            );

            builder.redirectErrorStream(true);

            Process process = builder.start();

            if (!process.waitFor(45, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return "ERROR: Windows UI Automation timed out.";
            }

            String output = new String(
                    process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8
            ).trim();

            if (process.exitValue() != 0) {
                return "ERROR: " + output;
            }

            return output;

        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        }
    }
}
