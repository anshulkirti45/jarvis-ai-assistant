
package com.anshul.jarvis.tools;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

@Service
public class WinAppCliService {

    private static final String CLI = "winapp";

    private String execute(String... args) {

        try {
            ProcessBuilder builder = new ProcessBuilder();

            String[] command = new String[args.length + 1];

            command[0] = CLI;

            System.arraycopy(
                    args,
                    0,
                    command,
                    1,
                    args.length
            );

            builder.command(command);
            builder.redirectErrorStream(true);

            Process process = builder.start();

            boolean completed = process.waitFor(
                    30,
                    TimeUnit.SECONDS
            );

            if (!completed) {
                process.destroyForcibly();
                return "Error: WinApp CLI command timed out.";
            }

            String output = new String(
                    process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8
            );

            if (process.exitValue() != 0) {
                return "WinApp CLI error: " + output;
            }

            return output.isBlank()
                    ? "Command executed successfully."
                    : output;

        } catch (IOException e) {

            return "Could not start WinApp CLI: " + e.getMessage();

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            return "WinApp CLI execution was interrupted.";
        }
    }

    // -------------------------------------------------
    // Restore and activate the target Windows application.
    // -------------------------------------------------

    private String restoreWindow(String app) {

        if (app == null || app.isBlank()) {
            return "Error: Application name cannot be empty.";
        }

        String escapedApp = app.replace("'", "''");

        String script = """
                $target = '%s'

                $window = Get-Process | Where-Object {
                    $_.MainWindowHandle -ne 0 -and
                    (
                        $_.ProcessName -ieq $target -or
                        $_.MainWindowTitle -like "*$target*"
                    )
                } | Select-Object -First 1

                if ($null -eq $window) {
                    Write-Output "ERROR: No visible application window found for $target"
                    exit 2
                }

                if (-not ("JarvisWindowControl" -as [type])) {
                    Add-Type @'
                using System;
                using System.Runtime.InteropServices;

                public class JarvisWindowControl {
                    [DllImport("user32.dll")]
                    public static extern bool ShowWindowAsync(
                        IntPtr hWnd,
                        int nCmdShow
                    );

                    [DllImport("user32.dll")]
                    public static extern bool SetForegroundWindow(
                        IntPtr hWnd
                    );
                }
                '@
                }

                [JarvisWindowControl]::ShowWindowAsync(
                    $window.MainWindowHandle,
                    9
                ) | Out-Null

                Start-Sleep -Milliseconds 400

                [JarvisWindowControl]::SetForegroundWindow(
                    $window.MainWindowHandle
                ) | Out-Null

                Write-Output "Window restored and activation requested: $($window.MainWindowTitle)"
                """.formatted(escapedApp);

        try {

            ProcessBuilder builder = new ProcessBuilder(
                    "powershell.exe",
                    "-NoProfile",
                    "-NonInteractive",
                    "-ExecutionPolicy",
                    "Bypass",
                    "-Command",
                    script
            );

            builder.redirectErrorStream(true);

            Process process = builder.start();

            boolean completed = process.waitFor(
                    10,
                    TimeUnit.SECONDS
            );

            if (!completed) {
                process.destroyForcibly();
                return "Error: Window restoration timed out.";
            }

            String output = new String(
                    process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8
            );

            if (process.exitValue() != 0) {
                return "Window restoration failed: " + output;
            }

            return output;

        } catch (IOException e) {

            return "Could not restore application window: "
                    + e.getMessage();

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();

            return "Window restoration was interrupted.";
        }
    }

    // -------------------------------------------------
    // Inspect Windows application UI.
    // -------------------------------------------------

    public String inspect(String app) {

        String restoreResult = restoreWindow(app);

        if (restoreResult.startsWith("Error")
                || restoreResult.startsWith("Window restoration failed")
                || restoreResult.startsWith("Could not")
                || restoreResult.startsWith("Window restoration was interrupted")) {
            return restoreResult;
        }

        String result = execute(
                "ui",
                "inspect",
                "-a",
                app,
                "--interactive"
        );

        return restoreResult + "\n" + result;
    }

    // -------------------------------------------------
    // Invoke a Windows UI control.
    // -------------------------------------------------

    public String invoke(String selector, String app) {

        String restoreResult = restoreWindow(app);

        if (restoreResult.startsWith("Error")
                || restoreResult.startsWith("Window restoration failed")
                || restoreResult.startsWith("Could not")
                || restoreResult.startsWith("Window restoration was interrupted")) {
            return restoreResult;
        }

        return execute(
                "ui",
                "invoke",
                selector,
                "-a",
                app
        );
    }

    // -------------------------------------------------
    // Set the value of a Windows UI control.
    // -------------------------------------------------

    public String setValue(
            String selector,
            String value,
            String app
    ) {

        String restoreResult = restoreWindow(app);

        if (restoreResult.startsWith("Error")
                || restoreResult.startsWith("Window restoration failed")
                || restoreResult.startsWith("Could not")
                || restoreResult.startsWith("Window restoration was interrupted")) {
            return restoreResult;
        }

        return execute(
                "ui",
                "set-value",
                selector,
                value,
                "-a",
                app
        );
    }

    // -------------------------------------------------
    // Get the value of a Windows UI control.
    // -------------------------------------------------

    public String getValue(String selector, String app) {

        String restoreResult = restoreWindow(app);

        if (restoreResult.startsWith("Error")
                || restoreResult.startsWith("Window restoration failed")
                || restoreResult.startsWith("Could not")
                || restoreResult.startsWith("Window restoration was interrupted")) {
            return restoreResult;
        }

        return execute(
                "ui",
                "get-value",
                selector,
                "-a",
                app
        );
    }

    // -------------------------------------------------
    // Get application UI status.
    // -------------------------------------------------

    public String status(String app) {

        String restoreResult = restoreWindow(app);

        if (restoreResult.startsWith("Error")
                || restoreResult.startsWith("Window restoration failed")
                || restoreResult.startsWith("Could not")
                || restoreResult.startsWith("Window restoration was interrupted")) {
            return restoreResult;
        }

        return execute(
                "ui",
                "status",
                "-a",
                app
        );
    }
}
