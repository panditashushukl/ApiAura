package com.shuklaji.apiaura.ai.provider;

import com.shuklaji.apiaura.ai.config.AiProperties;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * Groq API free-tier-first LLM provider implementation backed by {@link GroqChatModel}
 * and {@link GroqStreamingChatModel}.
 */
@Component
@RequiredArgsConstructor
public class GroqLlmProvider implements LlmProvider {

    private final AiProperties aiProperties;
    private final QuotaTrackingService quotaTrackingService;

    @Override
    public LlmProviderType type() {
        return LlmProviderType.GROQ;
    }

    @Override
    public boolean isConfigured() {
        return aiProperties.getGroq() != null && aiProperties.getGroq().isConfigured();
    }

    @Override
    public boolean isEnabled() {
        return aiProperties.getGroq() != null && aiProperties.getGroq().isEnabled();
    }

    @Override
    public Optional<ChatModel> createChatModel(ModelDescriptor descriptor) {
        if (!isConfigured()) {
            return Optional.empty();
        }
        AiProperties.Groq groq = aiProperties.getGroq();
        return Optional.of(new GroqChatModel(
                groq.getBaseUrl(),
                groq.getApiKey(),
                descriptor.modelId(),
                groq.getTemperature(),
                descriptor.maxOutputTokens(),
                Duration.ofSeconds(aiProperties.getRequestTimeoutSeconds()),
                quotaTrackingService
        ));
    }

    @Override
    public Optional<StreamingChatModel> createStreamingChatModel(ModelDescriptor descriptor) {
        if (!isConfigured()) {
            return Optional.empty();
        }
        AiProperties.Groq groq = aiProperties.getGroq();
        return Optional.of(new GroqStreamingChatModel(
                groq.getBaseUrl(),
                groq.getApiKey(),
                descriptor.modelId(),
                groq.getTemperature(),
                descriptor.maxOutputTokens(),
                Duration.ofSeconds(aiProperties.getRequestTimeoutSeconds()),
                quotaTrackingService
        ));
    }
}
