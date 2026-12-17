
package com.anshul.jarvis.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;

import java.util.List;

@Service
@Primary
public class RoutingModelProvider implements ModelProvider {

    private static final Logger logger =
            LoggerFactory.getLogger(RoutingModelProvider.class);

    private final GroqProvider groqProvider;
    private final OllamaProvider ollamaProvider;

    public RoutingModelProvider(
            GroqProvider groqProvider,
            OllamaProvider ollamaProvider
    ) {
        this.groqProvider = groqProvider;
        this.ollamaProvider = ollamaProvider;
    }

    @Override
    public String chat(List<ChatMessage> messages) {

        try {
            logger.info("Using Groq as primary AI provider.");
            return groqProvider.chat(messages);

        } catch (RestClientException | IllegalStateException e) {

            logger.warn(
                    "Groq chat request failed. Switching to Ollama. Reason: {}",
                    e.getMessage()
            );

            return ollamaProvider.chat(messages);
        }
    }

    @Override
    public String chatJson(List<ChatMessage> messages) {

        try {
            logger.info("Using Groq for strict JSON generation.");
            return groqProvider.chatJson(messages);

        } catch (HttpClientErrorException.BadRequest e) {

            // Do not execute an alternative, potentially incorrect
            // desktop action plan after a bad Groq request.
            logger.error(
                    "Groq rejected the JSON planning request. " +
                            "Ollama fallback was not executed. Reason: {}",
                    e.getResponseBodyAsString()
            );

            throw e;

        } catch (RestClientException | IllegalStateException e) {

            logger.warn(
                    "Groq JSON request failed. Switching to Ollama. Reason: {}",
                    e.getMessage()
            );

            return ollamaProvider.chatJson(messages);
        }
    }
}
