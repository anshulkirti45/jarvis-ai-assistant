
package com.anshul.jarvis.ai;

import com.anshul.jarvis.tools.ScreenshotService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class GroqVisionService {

    private final RestClient restClient;
    private final ScreenshotService screenshotService;
    private final String model;

    public GroqVisionService(
            RestClient.Builder restClientBuilder,
            ScreenshotService screenshotService,
            @Value("${jarvis.ai.groq.api-key}") String apiKey,
            @Value("${jarvis.ai.groq.vision-model}") String model
    ) {
        this.restClient = restClientBuilder
                .baseUrl("https://api.groq.com/openai/v1")
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();

        this.screenshotService = screenshotService;
        this.model = model;
    }

    public String analyzeScreen(String instruction) {

        try {
            // 1. Capture desktop
            BufferedImage screenshot =
                    screenshotService.captureScreen();

            // 2. Convert screenshot to JPEG bytes
            ByteArrayOutputStream outputStream =
                    new ByteArrayOutputStream();

            ImageIO.write(screenshot, "jpg", outputStream);

            // 3. Convert image to Base64
            String base64Image = Base64.getEncoder()
                    .encodeToString(outputStream.toByteArray());

            String imageDataUrl =
                    "data:image/jpeg;base64," + base64Image;

            // 4. Prepare multimodal message
            String screenInstruction = instruction
                    + "\n\nScreenshot dimensions: "
                    + screenshot.getWidth() + " x " + screenshot.getHeight()
                    + " pixels."
                    + "\nAll coordinates must refer to this original screenshot.";

            Map<String, Object> textContent = Map.of(
                    "type", "text",
                    "text", screenInstruction
            );

            Map<String, Object> imageContent = Map.of(
                    "type", "image_url",
                    "image_url", Map.of(
                            "url", imageDataUrl
                    )
            );

            Map<String, Object> userMessage = Map.of(
                    "role", "user",
                    "content", List.of(textContent, imageContent)
            );

            // 5. Prepare Groq request
            Map<String, Object> request = new HashMap<>();

            request.put("model", model);
            request.put("messages", List.of(
                    Map.of(
                            "role", "system",
                            "content", """
                                    You are the visual perception system
                                    of a Windows desktop AI assistant.

                                    Analyze the provided screenshot carefully.
                                    Follow the user's instruction.

                                    Return your response as valid JSON only.
                                    """
                    ),
                    userMessage
            ));

            request.put("stream", false);
            request.put(
                    "response_format",
                    Map.of("type", "json_object")
            );

            // 6. Send request
            GroqVisionResponse response = restClient.post()
                    .uri("/chat/completions")
                    .body(request)
                    .retrieve()
                    .body(GroqVisionResponse.class);

            // 7. Validate response
            if (response == null ||
                    response.choices() == null ||
                    response.choices().isEmpty() ||
                    response.choices().get(0).message() == null ||
                    response.choices().get(0).message().content() == null) {

                throw new IllegalStateException(
                        "Groq Vision returned an empty response."
                );
            }

            return response.choices().get(0).message().content();

        } catch (Exception e) {
            throw new RuntimeException(
                    "Failed to analyze desktop screenshot: "
                            + e.getMessage(), e
            );
        }
    }

    public record GroqVisionResponse(List<Choice> choices) {

        public record Choice(Message message) {
        }

        public record Message(String content) {
        }
    }
}
