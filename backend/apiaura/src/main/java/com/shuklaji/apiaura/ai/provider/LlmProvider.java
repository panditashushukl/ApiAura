package com.shuklaji.apiaura.ai.provider;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;

import java.util.Optional;

/**
 * Provider-independent LLM contract allowing Groq, Google Gemini, and future providers
 * to plug cleanly into {@link ModelRoutingService} and {@link RetryAndFallbackService}.
 */
public interface LlmProvider {

    LlmProviderType type();

    boolean isConfigured();

    boolean isEnabled();

    Optional<ChatModel> createChatModel(ModelDescriptor descriptor);

    Optional<StreamingChatModel> createStreamingChatModel(ModelDescriptor descriptor);
}
