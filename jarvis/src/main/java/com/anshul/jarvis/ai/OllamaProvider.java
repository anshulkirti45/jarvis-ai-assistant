package com.anshul.jarvis.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class OllamaProvider implements ModelProvider {

    private final RestClient restClient;
    private final String model;

    public OllamaProvider(
            RestClient.Builder restClientBuilder,
            @Value("${jarvis.ai.ollama.base-url}") String baseUrl,
            @Value("${jarvis.ai.ollama.model}") String model
    ) {
        this.restClient = restClientBuilder
                .baseUrl(baseUrl)
                .build();

        this.model = model;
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

        List<Map<String, String>> ollamaMessages = messages.stream()
                .map(message -> Map.of(
                        "role", message.role(),
                        "content", message.content()
                ))
                .toList();

        Map<String, Object> request = new HashMap<>();

        request.put("model", model);
        request.put("messages", ollamaMessages);
        request.put("stream", false);

        if (jsonFormat) {
            request.put("format", "json");
        }

        OllamaResponse response = restClient.post()
                .uri("/api/chat")
                .body(request)
                .retrieve()
                .body(OllamaResponse.class);

        if (response == null ||
                response.message() == null ||
                response.message().content() == null ||
                response.message().content().isBlank()) {

            throw new IllegalStateException(
                    "Ollama returned an empty response."
            );
        }

        return response.message().content();
    }

    public record OllamaResponse(Message message) {

        public record Message(String content) {
        }
    }
}