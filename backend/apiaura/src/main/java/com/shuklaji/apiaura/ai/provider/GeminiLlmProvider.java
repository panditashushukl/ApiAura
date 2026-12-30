package com.shuklaji.apiaura.ai.provider;

import com.shuklaji.apiaura.ai.config.AiProperties;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import dev.langchain4j.model.googleai.GoogleAiGeminiStreamingChatModel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * Google Gemini free-tier-first LLM provider implementation using LangChain4j's official
 * Google AI Gemini clients.
 */
@Component
@RequiredArgsConstructor
public class GeminiLlmProvider implements LlmProvider {

    private final AiProperties aiProperties;

    @Override
    public LlmProviderType type() {
        return LlmProviderType.GEMINI;
    }

    @Override
    public boolean isConfigured() {
        return aiProperties.getGemini() != null && aiProperties.getGemini().isConfigured();
    }

    @Override
    public boolean isEnabled() {
        return aiProperties.getGemini() != null && aiProperties.getGemini().isEnabled();
    }

    @Override
    public Optional<ChatModel> createChatModel(ModelDescriptor descriptor) {
        if (!isConfigured()) {
            return Optional.empty();
        }
        AiProperties.Gemini gemini = aiProperties.getGemini();
        return Optional.of(GoogleAiGeminiChatModel.builder()
                .apiKey(gemini.getApiKey().trim())
                .modelName(descriptor.modelId())
                .temperature(gemini.getTemperature())
                .maxOutputTokens(descriptor.maxOutputTokens())
                .timeout(Duration.ofSeconds(aiProperties.getRequestTimeoutSeconds()))
                .build());
    }

    @Override
    public Optional<StreamingChatModel> createStreamingChatModel(ModelDescriptor descriptor) {
        if (!isConfigured()) {
            return Optional.empty();
        }
        AiProperties.Gemini gemini = aiProperties.getGemini();
        return Optional.of(GoogleAiGeminiStreamingChatModel.builder()
                .apiKey(gemini.getApiKey().trim())
                .modelName(descriptor.modelId())
                .temperature(gemini.getTemperature())
                .maxOutputTokens(descriptor.maxOutputTokens())
                .timeout(Duration.ofSeconds(aiProperties.getRequestTimeoutSeconds()))
                .build());
    }
}
