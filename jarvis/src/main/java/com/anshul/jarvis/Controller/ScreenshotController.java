
package com.anshul.jarvis.Controller;

import com.anshul.jarvis.tools.ScreenshotService;
import com.anshul.jarvis.tools.WindowsAutomationService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import com.anshul.jarvis.ai.GroqVisionService;

@RestController
@RequestMapping("/api/jarvis")
public class ScreenshotController {

    private final ScreenshotService screenshotService;
    private final GroqVisionService groqVisionService;
    private final WindowsAutomationService windowsAutomationService;
    public ScreenshotController(ScreenshotService screenshotService,
                                GroqVisionService groqVisionService,
                                WindowsAutomationService windowsAutomationService) {
        this.screenshotService = screenshotService;
        this.groqVisionService = groqVisionService;
        this.windowsAutomationService = windowsAutomationService;
    }

    @GetMapping(value = "/screenshot", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> captureScreenshot() throws IOException {

        BufferedImage screenshot = screenshotService.captureScreen();

        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        ImageIO.write(screenshot, "png", outputStream);

        return ResponseEntity.ok(outputStream.toByteArray());
    }

    @GetMapping("/analyze-screen")
    public ResponseEntity<String> analyzeScreen() {

        String result = groqVisionService.analyzeScreen("""
            Identify the visible applications and their windows.

            Return JSON in this format:
            {
                "applications": [
                    {
                        "name": "Application name",
                        "visible": true
                    }
                ],
                "screen_description": "Brief description of the desktop"
            }

            Do not guess applications that you cannot identify.
            """);

        return ResponseEntity.ok(result);
    }

    @GetMapping("/locate-element")
    public ResponseEntity<String> locateElement(
            @RequestParam String target
    ) {

        String result = groqVisionService.analyzeScreen("""
            Find this UI element on the desktop: %s

            Return JSON in exactly this format:
            {
                "found": true,
                "element": "Element name",
                "x": 0,
                "y": 0,
                "width": 0,
                "height": 0,
                "center_x": 0,
                "center_y": 0,
                "confidence": 0.0
            }

            Instructions:
            - Coordinates must be pixel coordinates in the original screenshot.
            - x and y represent the top-left corner.
            - width and height represent the bounding box.
            - center_x and center_y represent its center.
            - If the element is not visible, return found=false.
            - Never invent coordinates.
            """.formatted(target));

        return ResponseEntity.ok(result);
    }
    @GetMapping("/inspect-window")
    public String inspectWindow(@RequestParam String title) {
        return windowsAutomationService.inspectWindow(title);
    }
}
