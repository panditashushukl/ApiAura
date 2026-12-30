package com.shuklaji.apiaura.ai.provider;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * LangChain4j {@link ChatModel} implementation targeting Groq's official OpenAI-compatible API,
 * parsing {@code x-ratelimit-*} and {@code Retry-After} headers directly into {@link QuotaTrackingService}.
 */
public class GroqChatModel implements ChatModel {

    private final HttpClient httpClient;
    private final String baseUrl;
    private final String apiKey;
    private final String modelId;
    private final double temperature;
    private final int maxOutputTokens;
    private final Duration timeout;
    private final QuotaTrackingService quotaTrackingService;

    public GroqChatModel(
            String baseUrl,
            String apiKey,
            String modelId,
            double temperature,
            int maxOutputTokens,
            Duration timeout,
            QuotaTrackingService quotaTrackingService
    ) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey.trim();
        this.modelId = modelId;
        this.temperature = temperature;
        this.maxOutputTokens = maxOutputTokens;
        this.timeout = timeout;
        this.quotaTrackingService = quotaTrackingService;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Override
    public ChatResponse doChat(ChatRequest request) {
        try {
            String body = GroqRequestMapper.toJsonBody(modelId, temperature, maxOutputTokens, request, false);
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .timeout(timeout)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<String> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            if (quotaTrackingService != null) {
                quotaTrackingService.updateFromHeaders(LlmProviderType.GROQ, modelId, response.headers());
            }

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                LlmFailureCategory category = LlmFailureClassifier.classifyHttpStatus(response.statusCode(), response.body());
                Long retryAfter = LlmFailureClassifier.extractRetryAfterSeconds(
                        response.headers().firstValue("retry-after").orElse(null),
                        response.body()
                );
                throw new LlmProviderException(
                        LlmProviderType.GROQ,
                        modelId,
                        category,
                        response.statusCode(),
                        retryAfter,
                        "Groq API error (HTTP " + response.statusCode() + ")"
                );
            }

            return GroqRequestMapper.parseCompletionResponse(response.body());
        } catch (LlmProviderException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new LlmProviderException(
                    LlmProviderType.GROQ,
                    modelId,
                    LlmFailureClassifier.classify(ex),
                    0,
                    null,
                    "Groq request failed: " + ex.getMessage(),
                    ex
            );
        }
    }
}
