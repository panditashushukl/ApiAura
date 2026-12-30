package com.shuklaji.apiaura.ai.provider;

import com.shuklaji.apiaura.ai.config.AiProperties;
import com.shuklaji.apiaura.ai.usage.AiUsageTrackingService;
import com.sun.net.httpserver.HttpServer;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.output.TokenUsage;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DualProviderRoutingTest {

    private AiProperties defaultProps(boolean groqKey, boolean geminiKey) {
        AiProperties props = new AiProperties();
        props.setFreeTierOnly(true);
        props.setMaxRetriesPerModel(1);
        props.setCircuitBreakerFailureThreshold(2);
        props.setCircuitBreakerOpenSeconds(60);
        props.setCacheTtlSeconds(120);
        props.getGroq().setApiKey(groqKey ? "test-groq-key" : "");
        props.getGemini().setApiKey(geminiKey ? "test-gemini-key" : "");
        return props;
    }

    @Test
    void routesSimpleTasksToGroqFastAndSecurityReasoningToGemini() {
        AiProperties props = defaultProps(true, true);
        ModelRegistry registry = new ModelRegistry(props);
        ProviderHealthService health = new ProviderHealthService(props);
        QuotaTrackingService quota = new QuotaTrackingService();
        ModelRoutingService router = new ModelRoutingService(registry, health, quota);

        var simpleCandidates = router.route(TaskCapability.SIMPLE_CLASSIFICATION, false, false, false, 300);
        assertFalse(simpleCandidates.isEmpty());
        assertEquals(LlmProviderType.GROQ, simpleCandidates.get(0).model().provider());
        assertEquals(props.getGroq().getFastModel(), simpleCandidates.get(0).model().modelId());

        var securityCandidates = router.route(TaskCapability.SECURITY_ANALYSIS, false, false, false, 2000);
        assertFalse(securityCandidates.isEmpty());
        assertEquals(LlmProviderType.GEMINI, securityCandidates.get(0).model().provider());

        // Large context exceeding 128K tokens must automatically route to Gemini (1M window)
        var hugeContext = router.route(TaskCapability.API_ANALYSIS, false, false, false, 200_000);
        assertFalse(hugeContext.isEmpty());
        assertTrue(hugeContext.stream().allMatch(c -> c.model().provider() == LlmProviderType.GEMINI));
    }

    @Test
    void excludesPaidModelsWhenFreeTierOnlyEnabled() {
        AiProperties props = defaultProps(true, true);
        props.getGroq().setFreeTier(false);
        props.getGemini().setFreeTier(true);
        ModelRegistry registry = new ModelRegistry(props);

        var eligible = registry.eligibleModels(TaskCapability.SIMPLE_CLASSIFICATION, false, false, false, 100);
        assertTrue(eligible.stream().noneMatch(m -> m.provider() == LlmProviderType.GROQ));
        assertTrue(eligible.stream().anyMatch(m -> m.provider() == LlmProviderType.GEMINI));
    }

    @Test
    void fallsBackFromGroqToGeminiOnRateLimitAndRespectsCooldown() {
        AiProperties props = defaultProps(true, true);
        ModelRegistry registry = new ModelRegistry(props);
        ProviderHealthService health = new ProviderHealthService(props);
        QuotaTrackingService quota = new QuotaTrackingService();
        ModelRoutingService router = new ModelRoutingService(registry, health, quota);
        AiUsageTrackingService usage = mock(AiUsageTrackingService.class);

        ChatModel failingGroq = mock(ChatModel.class);
        when(failingGroq.chat(any(ChatRequest.class))).thenThrow(
                new LlmProviderException(LlmProviderType.GROQ, props.getGroq().getFastModel(),
                        LlmFailureCategory.RATE_LIMIT, 429, 60L, "Rate limited")
        );

        ChatModel workingGemini = mock(ChatModel.class);
        when(workingGemini.chat(any(ChatRequest.class))).thenReturn(
                ChatResponse.builder()
                        .aiMessage(AiMessage.from("Fallback Gemini answer"))
                        .tokenUsage(new TokenUsage(10, 5, 15))
                        .build()
        );

        LlmProvider groqProvider = stubProvider(LlmProviderType.GROQ, failingGroq, null);
        LlmProvider geminiProvider = stubProvider(LlmProviderType.GEMINI, workingGemini, null);

        RetryAndFallbackService service = new RetryAndFallbackService(
                props, router, health, quota, usage, List.of(groqProvider, geminiProvider)
        );

        ChatRequest req = ChatRequest.builder().messages(List.of(UserMessage.from("summarize APIs"))).build();
        RetryAndFallbackService.ExecutionContext ctx = new RetryAndFallbackService.ExecutionContext(
                null, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "planner_agent", TaskCapability.SUMMARIZATION, 100, false, false
        );

        var result = service.executeSync(req, ctx);
        assertEquals(LlmProviderType.GEMINI, result.provider());
        assertTrue(result.fallbackUsed());
        assertEquals("Fallback Gemini answer", result.response().aiMessage().text());

        // Groq fast model must now be throttled and circuit-opened
        assertFalse(quota.isAvailable(LlmProviderType.GROQ, props.getGroq().getFastModel(), 50));
        assertEquals(ProviderHealthService.CircuitState.OPEN,
                health.snapshot(LlmProviderType.GROQ, props.getGroq().getFastModel()).state());

        // Second identical summarization request must hit the bounded TTL cache with zero extra calls
        var cached = service.executeSync(req, ctx);
        assertTrue(cached.cacheHit());
        verify(workingGemini, times(1)).chat(any(ChatRequest.class));
    }

    @Test
    void stopsRetryingAuthFailureImmediatelyAndOpensCircuit() {
        AiProperties props = defaultProps(true, false);
        ModelRegistry registry = new ModelRegistry(props);
        ProviderHealthService health = new ProviderHealthService(props);
        QuotaTrackingService quota = new QuotaTrackingService();
        ModelRoutingService router = new ModelRoutingService(registry, health, quota);
        AiUsageTrackingService usage = mock(AiUsageTrackingService.class);

        ChatModel authFailModel = mock(ChatModel.class);
        when(authFailModel.chat(any(ChatRequest.class))).thenThrow(
                new LlmProviderException(LlmProviderType.GROQ, props.getGroq().getFastModel(),
                        LlmFailureCategory.AUTH_FAILURE, 401, null, "Invalid API key")
        );

        RetryAndFallbackService service = new RetryAndFallbackService(
                props, router, health, quota, usage, List.of(stubProvider(LlmProviderType.GROQ, authFailModel, null))
        );

        ChatRequest req = ChatRequest.builder().messages(List.of(UserMessage.from("classify this"))).build();
        RetryAndFallbackService.ExecutionContext ctx = new RetryAndFallbackService.ExecutionContext(
                null, null, null, null, "classifier", TaskCapability.SIMPLE_CLASSIFICATION, 50, false, false
        );

        assertThrows(LlmProviderException.class, () -> service.executeSync(req, ctx));
        // Even though maxRetriesPerModel=1, permanent AUTH_FAILURE must be attempted only once per model
        verify(authFailModel, times(2)).chat(any(ChatRequest.class)); // 1x fastModel + 1x primaryModel
        assertEquals(ProviderHealthService.CircuitState.OPEN,
                health.snapshot(LlmProviderType.GROQ, props.getGroq().getFastModel()).state());
    }

    @Test
    void returnsControlledErrorWhenBothProvidersRateLimited() {
        AiProperties props = defaultProps(true, true);
        ModelRegistry registry = new ModelRegistry(props);
        ProviderHealthService health = new ProviderHealthService(props);
        QuotaTrackingService quota = new QuotaTrackingService();
        quota.recordRateLimit(LlmProviderType.GROQ, props.getGroq().getFastModel(), 60L);
        quota.recordRateLimit(LlmProviderType.GROQ, props.getGroq().getModel(), 60L);
        quota.recordRateLimit(LlmProviderType.GEMINI, props.getGemini().getModel(), 60L);
        quota.recordRateLimit(LlmProviderType.GEMINI, props.getGemini().getReasoningModel(), 60L);

        ModelRoutingService router = new ModelRoutingService(registry, health, quota);
        RetryAndFallbackService service = new RetryAndFallbackService(
                props, router, health, quota, mock(AiUsageTrackingService.class), List.of()
        );

        ChatRequest req = ChatRequest.builder().messages(List.of(UserMessage.from("hi"))).build();
        RetryAndFallbackService.ExecutionContext ctx = new RetryAndFallbackService.ExecutionContext(
                null, null, null, null, "planner", TaskCapability.INTENT_DETECTION, 50, false, false
        );

        LlmProviderException ex = assertThrows(LlmProviderException.class, () -> service.executeSync(req, ctx));
        assertEquals(LlmFailureCategory.RATE_LIMIT, ex.getCategory());
    }

    @Test
    void executesGroqChatModelAndStreamingModelAgainstLocalHttpStub() throws Exception {
        AtomicInteger callCount = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/openai/v1/chat/completions", exchange -> {
            int n = callCount.incrementAndGet();
            String reqBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("x-ratelimit-remaining-requests", "29");
            exchange.getResponseHeaders().add("x-ratelimit-remaining-tokens", "5400");

            if (reqBody.contains("\"stream\":true")) {
                String sse = "data: {\"choices\":[{\"delta\":{\"content\":\"Hello \"}}]}\n\n"
                        + "data: {\"choices\":[{\"delta\":{\"content\":\"Groq\"}}]}\n\n"
                        + "data: {\"choices\":[],\"usage\":{\"prompt_tokens\":5,\"completion_tokens\":2,\"total_tokens\":7}}\n\n"
                        + "data: [DONE]\n\n";
                byte[] bytes = sse.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "text/event-stream");
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
                return;
            }

            if (n == 1) {
                String json = """
                        {
                          "choices": [{
                            "message": {
                              "role": "assistant",
                              "content": "",
                              "tool_calls": [{
                                "id": "call_1",
                                "type": "function",
                                "function": {"name": "list_project_apis", "arguments": "{}"}
                              }]
                            }
                          }],
                          "usage": {"prompt_tokens": 12, "completion_tokens": 6, "total_tokens": 18}
                        }
                        """;
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
                return;
            }

            exchange.getResponseHeaders().add("retry-after", "15");
            byte[] err = "{\"error\":{\"message\":\"rate_limit_exceeded\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(429, err.length);
            exchange.getResponseBody().write(err);
            exchange.close();
        });
        server.start();

        try {
            String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/openai/v1";
            QuotaTrackingService quota = new QuotaTrackingService(Clock.fixed(Instant.parse("2026-12-30T03:00:00Z"), ZoneOffset.UTC));
            GroqChatModel model = new GroqChatModel(baseUrl, "gsk_test", "llama-3.3-70b-versatile", 0.2, 512, Duration.ofSeconds(5), quota);

            ToolSpecification spec = ToolSpecification.builder()
                    .name("list_project_apis")
                    .description("Lists project APIs")
                    .parameters(JsonObjectSchema.builder().build())
                    .build();
            ChatRequest req = ChatRequest.builder()
                    .messages(List.of(UserMessage.from("list apis")))
                    .toolSpecifications(List.of(spec))
                    .build();

            ChatResponse resp = model.chat(req);
            assertTrue(resp.aiMessage().hasToolExecutionRequests());
            assertEquals("list_project_apis", resp.aiMessage().toolExecutionRequests().get(0).name());
            assertEquals(18, resp.tokenUsage().totalTokenCount());
            assertEquals(29, quota.snapshot(LlmProviderType.GROQ, "llama-3.3-70b-versatile").remainingRequestsHeader());

            // Streaming call
            GroqStreamingChatModel streamModel = new GroqStreamingChatModel(baseUrl, "gsk_test", "llama-3.3-70b-versatile", 0.2, 512, Duration.ofSeconds(5), quota);
            StringBuilder tokens = new StringBuilder();
            CompletableFuture<ChatResponse> done = new CompletableFuture<>();
            streamModel.chat(ChatRequest.builder().messages(List.of(UserMessage.from("hi"))).build(), new StreamingChatResponseHandler() {
                @Override
                public void onPartialResponse(String partialResponse) {
                    tokens.append(partialResponse);
                }

                @Override
                public void onCompleteResponse(ChatResponse completeResponse) {
                    done.complete(completeResponse);
                }

                @Override
                public void onError(Throwable error) {
                    done.completeExceptionally(error);
                }
            });
            ChatResponse streamed = done.get(5, TimeUnit.SECONDS);
            assertEquals("Hello Groq", tokens.toString());
            assertEquals(7, streamed.tokenUsage().totalTokenCount());

            // 429 rate limit classification + Retry-After parsing
            LlmProviderException rateEx = assertThrows(LlmProviderException.class, () -> model.chat(req));
            assertEquals(LlmFailureCategory.RATE_LIMIT, rateEx.getCategory());
            assertEquals(429, rateEx.getHttpStatus());
            assertEquals(15L, rateEx.getRetryAfterSeconds());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void validatesGroundingAndClassifiesCapabilities() {
        UUID realId = UUID.randomUUID();
        UUID fakeId = UUID.randomUUID();
        AiQualityValidator validator = new AiQualityValidator();

        var report = validator.validateGrounding(
                "Endpoint " + realId + " exists, unlike " + fakeId,
                "Active Project: apiId=" + realId
        );
        assertFalse(report.grounded());
        assertEquals(List.of(fakeId.toString()), report.unverifiedIds());

        TaskCapabilityClassifier classifier = new TaskCapabilityClassifier();
        assertEquals(TaskCapability.SECURITY_ANALYSIS,
                classifier.classify(List.of(UserMessage.from("Analyze JWT RBAC security vulnerabilities")), true).capability());
        assertEquals(TaskCapability.TEST_GENERATION,
                classifier.classify(List.of(UserMessage.from("Generate test cases with aura.test assertions")), true).capability());
        assertEquals(TaskCapability.SUMMARIZATION,
                classifier.classify(List.of(UserMessage.from("Summarize all folders in this project")), true).capability());
    }

    private LlmProvider stubProvider(LlmProviderType type, ChatModel sync, StreamingChatModel stream) {
        return new LlmProvider() {
            @Override
            public LlmProviderType type() {
                return type;
            }

            @Override
            public boolean isConfigured() {
                return true;
            }

            @Override
            public boolean isEnabled() {
                return true;
            }

            @Override
            public Optional<ChatModel> createChatModel(ModelDescriptor descriptor) {
                return Optional.ofNullable(sync);
            }

            @Override
            public Optional<StreamingChatModel> createStreamingChatModel(ModelDescriptor descriptor) {
                return Optional.ofNullable(stream);
            }
        };
    }
}
