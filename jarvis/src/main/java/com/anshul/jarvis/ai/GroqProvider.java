
package com.anshul.jarvis.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class GroqProvider implements ModelProvider {

    private final RestClient restClient;
    private final String model;

    public GroqProvider(
            RestClient.Builder restClientBuilder,
            @Value("${jarvis.ai.groq.api-key}") String apiKey,
            @Value("${jarvis.ai.groq.model}") String model
    ) {
        this.restClient = restClientBuilder
                .baseUrl("https://api.groq.com/openai/v1")
                .defaultHeader("Authorization", "Bearer " + apiKey)
                .build();

        this.model = model;

        System.out.println(
                "Groq API key loaded: " +
                        (apiKey != null && !apiKey.isBlank())
        );

        System.out.println(
                "Groq API key length: " +
                        (apiKey == null ? 0 : apiKey.length())
        );
    }

    @Override
    public String chat(List<ChatMessage> messages) {
        return sendRequest(messages, false);
    }

    @Override
    public String chatJson(List<ChatMessage> messages) {
        return sendRequest(messages, true);
    }

    private String sendRequest(
            List<ChatMessage> messages,
            boolean jsonFormat
    ) {

        List<Map<String, String>> groqMessages = messages.stream()
                .map(message -> Map.of(
                        "role", message.role(),
                        "content", message.content()
                ))
                .toList();

        Map<String, Object> request = new HashMap<>();

        request.put("model", model);
        request.put("messages", groqMessages);
        request.put("stream", false);
        System.out.println("\n========== GROQ REQUEST DEBUG ==========");
        System.out.println("Model: " + model);
        System.out.println("JSON mode: " + jsonFormat);
        System.out.println("Response format: " + request.get("response_format"));
        System.out.println("Request keys: " + request.keySet());

        System.out.println("Messages:");
        for (Map<String, String> message : groqMessages) {
            System.out.println(
                    "Role: " + message.get("role")
                            + " | Content length: " + message.get("content").length()
            );
        }
        System.out.println("========================================\n");

        /*
         * JSON Object Mode:
         * The model must return valid JSON, but it does not have
         * to include irrelevant or unused argument properties.
         *
         * This avoids the strict schema validation error caused
         * by omitted fields such as startX and startY.
         */
        if (jsonFormat) {
            request.put(
                    "response_format",
                    Map.of("type", "json_object")
            );
        }

        GroqResponse response = restClient.post()
                .uri("/chat/completions")
                .body(request)
                .retrieve()
                .body(GroqResponse.class);

        if (response == null ||
                response.choices() == null ||
                response.choices().isEmpty() ||
                response.choices().get(0).message() == null ||
                response.choices().get(0).message().content() == null ||
                response.choices().get(0).message().content().isBlank()) {

            throw new IllegalStateException(
                    "Groq returned an empty response."
            );
        }

        return response.choices().get(0).message().content();
    }

    public record GroqResponse(List<Choice> choices) {

        public record Choice(Message message) {
        }

        public record Message(String content) {
        }
    }
}
