package com.shuklaji.apiaura.ai.provider;

import com.fasterxml.jackson.databind.JsonNode;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.output.TokenUsage;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * LangChain4j {@link StreamingChatModel} implementation consuming Groq SSE streams
 * with incremental text deltas, tool-call assembly, token usage extraction, and rate-limit header tracking.
 */
public class GroqStreamingChatModel implements StreamingChatModel {

    private final HttpClient httpClient;
    private final String baseUrl;
    private final String apiKey;
    private final String modelId;
    private final double temperature;
    private final int maxOutputTokens;
    private final Duration timeout;
    private final QuotaTrackingService quotaTrackingService;

    public GroqStreamingChatModel(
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
    public void doChat(ChatRequest request, StreamingChatResponseHandler handler) {
        try {
            String body = GroqRequestMapper.toJsonBody(modelId, temperature, maxOutputTokens, request, true);
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/chat/completions"))
                    .timeout(timeout)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .header("Accept", "text/event-stream")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();

            HttpResponse<InputStream> response = httpClient.send(httpRequest, HttpResponse.BodyHandlers.ofInputStream());
            if (quotaTrackingService != null) {
                quotaTrackingService.updateFromHeaders(LlmProviderType.GROQ, modelId, response.headers());
            }

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                String errorBody;
                try (InputStream errStream = response.body()) {
                    errorBody = new String(errStream.readAllBytes(), StandardCharsets.UTF_8);
                }
                LlmFailureCategory category = LlmFailureClassifier.classifyHttpStatus(response.statusCode(), errorBody);
                Long retryAfter = LlmFailureClassifier.extractRetryAfterSeconds(
                        response.headers().firstValue("retry-after").orElse(null),
                        errorBody
                );
                handler.onError(new LlmProviderException(
                        LlmProviderType.GROQ,
                        modelId,
                        category,
                        response.statusCode(),
                        retryAfter,
                        "Groq streaming API error (HTTP " + response.statusCode() + ")"
                ));
                return;
            }

            StringBuilder fullText = new StringBuilder();
            Map<Integer, ToolCallAccumulator> toolAccumulators = new LinkedHashMap<>();
            TokenUsage usage = null;

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(response.body(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (!line.startsWith("data:")) {
                        continue;
                    }
                    String data = line.substring(5).trim();
                    if (data.isEmpty() || "[DONE]".equals(data)) {
                        continue;
                    }
                    JsonNode root = GroqRequestMapper.MAPPER.readTree(data);
                    JsonNode usageNode = root.path("usage");
                    if (!usageNode.isMissingNode() && !usageNode.isNull()) {
                        usage = GroqRequestMapper.parseTokenUsage(usageNode);
                    }
                    JsonNode choices = root.path("choices");
                    if (!choices.isArray() || choices.isEmpty()) {
                        continue;
                    }
                    JsonNode delta = choices.get(0).path("delta");
                    if (delta.path("content").isTextual()) {
                        String token = delta.path("content").asText();
                        if (!token.isEmpty()) {
                            fullText.append(token);
                            handler.onPartialResponse(token);
                        }
                    }
                    JsonNode toolDeltas = delta.path("tool_calls");
                    if (toolDeltas.isArray()) {
                        for (JsonNode td : toolDeltas) {
                            int idx = td.path("index").asInt(0);
                            ToolCallAccumulator acc = toolAccumulators.computeIfAbsent(idx, i -> new ToolCallAccumulator());
                            if (td.path("id").isTextual()) acc.id = td.path("id").asText();
                            JsonNode fn = td.path("function");
                            if (fn.path("name").isTextual()) acc.name.append(fn.path("name").asText());
                            if (fn.path("arguments").isTextual()) acc.arguments.append(fn.path("arguments").asText());
                        }
                    }
                }
            }

            List<ToolExecutionRequest> toolRequests = new ArrayList<>();
            for (ToolCallAccumulator acc : toolAccumulators.values()) {
                toolRequests.add(ToolExecutionRequest.builder()
                        .id(acc.id != null ? acc.id : "call_" + toolRequests.size())
                        .name(acc.name.toString())
                        .arguments(acc.arguments.isEmpty() ? "{}" : acc.arguments.toString())
                        .build());
            }

            AiMessage aiMessage = toolRequests.isEmpty()
                    ? AiMessage.from(fullText.toString())
                    : AiMessage.from(fullText.toString(), toolRequests);

            handler.onCompleteResponse(ChatResponse.builder()
                    .aiMessage(aiMessage)
                    .tokenUsage(usage)
                    .build());
        } catch (Exception ex) {
            handler.onError(new LlmProviderException(
                    LlmProviderType.GROQ,
                    modelId,
                    LlmFailureClassifier.classify(ex),
                    0,
                    null,
                    "Groq stream failed: " + ex.getMessage(),
                    ex
            ));
        }
    }

    private static final class ToolCallAccumulator {
        String id;
        final StringBuilder name = new StringBuilder();
        final StringBuilder arguments = new StringBuilder();
    }
}
