package com.anshul.jarvis.ai;

import java.util.List;

public interface ModelProvider {
    String chat(List<ChatMessage> messages);
    String chatJson(List<ChatMessage> messages);
}
