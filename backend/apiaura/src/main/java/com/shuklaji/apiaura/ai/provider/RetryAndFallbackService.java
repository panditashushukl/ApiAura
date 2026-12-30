package com.shuklaji.apiaura.ai.provider;

import com.shuklaji.apiaura.ai.config.AiProperties;
import com.shuklaji.apiaura.ai.usage.AiUsageTrackingService;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.output.TokenUsage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Executes LLM requests across dynamically ranked Groq and Google Gemini candidates with:
 * <ul>
 *   <li>bounded TTL exact/semantic cache for deterministic non-tool classification/summary turns</li>
 *   <li>exponential backoff with jitter for transient errors</li>
 *   <li>immediate skip to fallback on rate limits, auth failures, or missing models</li>
 *   <li>circuit-breaker & quota tracking integration</li>
 *   <li>per-attempt usage telemetry recording</li>
 * </ul>
 */
@Slf4j
@Service
public class RetryAndFallbackService {

    private static final int MAX_CACHE_ENTRIES = 256;

    private final AiProperties aiProperties;
    private final ModelRoutingService routingService;
    private final ProviderHealthService healthService;
    private final QuotaTrackingService quotaTrackingService;
    private final AiUsageTrackingService usageTrackingService;
    private final Map<LlmProviderType, LlmProvider> providersByType = new EnumMap<>(LlmProviderType.class);
    private final ConcurrentHashMap<String, CacheEntry> responseCache = new ConcurrentHashMap<>();

    public RetryAndFallbackService(
            AiProperties aiProperties,
            ModelRoutingService routingService,
            ProviderHealthService healthService,
            QuotaTrackingService quotaTrackingService,
            AiUsageTrackingService usageTrackingService,
            List<LlmProvider> providers
    ) {
        this.aiProperties = aiProperties;
        this.routingService = routingService;
        this.healthService = healthService;
        this.quotaTrackingService = quotaTrackingService;
        this.usageTrackingService = usageTrackingService;
        for (LlmProvider p : providers) {
            this.providersByType.put(p.type(), p);
        }
    }

    public record ExecutionContext(
            UUID organizationId,
            UUID projectId,
            UUID userId,
            UUID sessionId,
            String agentNode,
            TaskCapability capability,
            int estimatedInputTokens,
            boolean requireToolCalling,
            boolean requireStructuredOutput
    ) {
    }

    public record ExecutionResult(
            ChatResponse response,
            LlmProviderType provider,
            String modelId,
            String qualifiedModelName,
            TaskCapability capability,
            String routingReason,
            boolean fallbackUsed,
            boolean cacheHit,
            long latencyMs
    ) {
    }

    public ExecutionResult executeSync(ChatRequest request, ExecutionContext ctx) {
        boolean cacheable = isCacheable(ctx);
        String cacheKey = cacheable ? computeCacheKey(request, ctx) : null;
        if (cacheKey != null) {
            CacheEntry cached = responseCache.get(cacheKey);
            if (cached != null && Instant.now().isBefore(cached.expiresAt())) {
                usageTrackingService.record(new AiUsageTrackingService.UsageRecord(
                        ctx.organizationId(), ctx.projectId(), ctx.userId(), ctx.sessionId(),
                        cached.result.provider(), cached.result.modelId(), ctx.capability(), ctx.agentNode(),
                        0, 0, 0, 0L, true, false, false, true, true, null, null, "response cache hit"
                ));
                return new ExecutionResult(
                        cached.result.response(),
                        cached.result.provider(),
                        cached.result.modelId(),
                        cached.result.qualifiedModelName(),
                        ctx.capability(),
                        "response cache hit",
                        false,
                        true,
                        0L
                );
            }
        }

        List<ModelRoutingService.RoutingCandidate> candidates = routingService.route(
                ctx.capability(),
                ctx.requireToolCalling(),
                false,
                ctx.requireStructuredOutput(),
                ctx.estimatedInputTokens()
        );
        if (candidates.isEmpty()) {
            throw new LlmProviderException(
                    LlmProviderType.GROQ,
                    "none",
                    LlmFailureCategory.RATE_LIMIT,
                    503,
                    30L,
                    "No eligible AI provider model is currently healthy or within free-tier quota."
            );
        }

        Exception lastError = null;
        for (int i = 0; i < candidates.size(); i++) {
            ModelRoutingService.RoutingCandidate candidate = candidates.get(i);
            ModelDescriptor model = candidate.model();
            boolean isFallback = i > 0;

            LlmProvider provider = providersByType.get(model.provider());
            if (provider == null || !provider.isConfigured()) {
                continue;
            }
            Optional<ChatModel> chatModelOpt = provider.createChatModel(model);
            if (chatModelOpt.isEmpty()) {
                continue;
            }
            ChatModel chatModel = chatModelOpt.get();

            int maxAttempts = Math.max(1, 1 + aiProperties.getMaxRetriesPerModel());
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                long started = System.nanoTime();
                try {
                    ChatResponse response = chatModel.chat(request);
                    long latencyMs = Math.max(1L, (System.nanoTime() - started) / 1_000_000L);
                    TokenUsage usage = response.tokenUsage();
                    int inTok = usage != null && usage.inputTokenCount() != null ? usage.inputTokenCount() : 0;
                    int outTok = usage != null && usage.outputTokenCount() != null ? usage.outputTokenCount() : 0;
                    int totTok = usage != null && usage.totalTokenCount() != null ? usage.totalTokenCount() : (inTok + outTok);

                    healthService.recordSuccess(model.provider(), model.modelId());
                    quotaTrackingService.recordSuccess(model.provider(), model.modelId(), inTok, outTok);
                    usageTrackingService.record(new AiUsageTrackingService.UsageRecord(
                            ctx.organizationId(), ctx.projectId(), ctx.userId(), ctx.sessionId(),
                            model.provider(), model.modelId(), ctx.capability(), ctx.agentNode(),
                            inTok, outTok, totTok, latencyMs, true, isFallback, false, model.freeTier(), false,
                            null, null, candidate.routingReason()
                    ));

                    ExecutionResult result = new ExecutionResult(
                            response,
                            model.provider(),
                            model.modelId(),
                            model.qualifiedName(),
                            ctx.capability(),
                            candidate.routingReason(),
                            isFallback,
                            false,
                            latencyMs
                    );
                    if (cacheKey != null) {
                        storeCache(cacheKey, result);
                    }
                    return result;
                } catch (Exception ex) {
                    long latencyMs = Math.max(1L, (System.nanoTime() - started) / 1_000_000L);
                    LlmFailureCategory category = LlmFailureClassifier.classify(ex);
                    Long retryAfter = (ex instanceof LlmProviderException pe) ? pe.getRetryAfterSeconds() : null;
                    if (category == LlmFailureCategory.RATE_LIMIT) {
                        quotaTrackingService.recordRateLimit(model.provider(), model.modelId(), retryAfter);
                    }
                    healthService.recordFailure(model.provider(), model.modelId(), category, ex.getMessage(), retryAfter);
                    usageTrackingService.record(new AiUsageTrackingService.UsageRecord(
                            ctx.organizationId(), ctx.projectId(), ctx.userId(), ctx.sessionId(),
                            model.provider(), model.modelId(), ctx.capability(), ctx.agentNode(),
                            0, 0, 0, latencyMs, false, isFallback, category == LlmFailureCategory.RATE_LIMIT,
                            model.freeTier(), false, category, ex.getMessage(), candidate.routingReason()
                    ));
                    lastError = ex;

                    log.warn("LLM call failed provider={} model={} category={} attempt={}/{} fallback={}",
                            model.provider(), model.modelId(), category, attempt, maxAttempts, isFallback);

                    if (!category.triggersFallback()) {
                        throw ex;
                    }
                    if (!category.isRetryable() || attempt >= maxAttempts) {
                        break; // Move directly to next fallback candidate
                    }
                    sleepWithBackoff(attempt);
                }
            }
        }

        if (lastError instanceof RuntimeException re) {
            throw re;
        }
        throw new LlmProviderException(
                LlmProviderType.GROQ,
                "none",
                LlmFailureCategory.TEMPORARY_OUTAGE,
                503,
                null,
                "All configured AI providers failed to handle the request",
                lastError
        );
    }

    public void executeStream(
            ChatRequest request,
            ExecutionContext ctx,
            StreamingChatResponseHandler downstreamHandler,
            java.util.function.Consumer<ExecutionResultMeta> metaListener
    ) {
        List<ModelRoutingService.RoutingCandidate> candidates = routingService.route(
                ctx.capability(),
                ctx.requireToolCalling(),
                true,
                ctx.requireStructuredOutput(),
                ctx.estimatedInputTokens()
        );
        if (candidates.isEmpty()) {
            downstreamHandler.onError(new LlmProviderException(
                    LlmProviderType.GROQ,
                    "none",
                    LlmFailureCategory.RATE_LIMIT,
                    503,
                    30L,
                    "No eligible AI provider model is currently healthy or within free-tier quota."
            ));
            return;
        }
        attemptStreamCandidate(request, ctx, candidates, 0, downstreamHandler, metaListener);
    }

    public record ExecutionResultMeta(
            LlmProviderType provider,
            String modelId,
            String qualifiedModelName,
            TaskCapability capability,
            String routingReason,
            boolean fallbackUsed
    ) {
    }

    private void attemptStreamCandidate(
            ChatRequest request,
            ExecutionContext ctx,
            List<ModelRoutingService.RoutingCandidate> candidates,
            int index,
            StreamingChatResponseHandler downstreamHandler,
            java.util.function.Consumer<ExecutionResultMeta> metaListener
    ) {
        if (index >= candidates.size()) {
            downstreamHandler.onError(new LlmProviderException(
                    LlmProviderType.GROQ,
                    "none",
                    LlmFailureCategory.TEMPORARY_OUTAGE,
                    503,
                    null,
                    "All configured streaming AI providers failed."
            ));
            return;
        }

        ModelRoutingService.RoutingCandidate candidate = candidates.get(index);
        ModelDescriptor model = candidate.model();
        boolean isFallback = index > 0;

        LlmProvider provider = providersByType.get(model.provider());
        Optional<StreamingChatModel> streamOpt = provider != null ? provider.createStreamingChatModel(model) : Optional.empty();
        if (streamOpt.isEmpty()) {
            attemptStreamCandidate(request, ctx, candidates, index + 1, downstreamHandler, metaListener);
            return;
        }

        if (metaListener != null) {
            metaListener.accept(new ExecutionResultMeta(
                    model.provider(),
                    model.modelId(),
                    model.qualifiedName(),
                    ctx.capability(),
                    candidate.routingReason(),
                    isFallback
            ));
        }

        long started = System.nanoTime();
        java.util.concurrent.atomic.AtomicBoolean emittedToken = new java.util.concurrent.atomic.AtomicBoolean(false);

        streamOpt.get().chat(request, new StreamingChatResponseHandler() {
            @Override
            public void onPartialResponse(String partialResponse) {
                emittedToken.set(true);
                downstreamHandler.onPartialResponse(partialResponse);
            }

            @Override
            public void onCompleteResponse(ChatResponse completeResponse) {
                long latencyMs = Math.max(1L, (System.nanoTime() - started) / 1_000_000L);
                TokenUsage usage = completeResponse.tokenUsage();
                int inTok = usage != null && usage.inputTokenCount() != null ? usage.inputTokenCount() : 0;
                int outTok = usage != null && usage.outputTokenCount() != null ? usage.outputTokenCount() : 0;
                int totTok = usage != null && usage.totalTokenCount() != null ? usage.totalTokenCount() : (inTok + outTok);
                healthService.recordSuccess(model.provider(), model.modelId());
                quotaTrackingService.recordSuccess(model.provider(), model.modelId(), inTok, outTok);
                usageTrackingService.record(new AiUsageTrackingService.UsageRecord(
                        ctx.organizationId(), ctx.projectId(), ctx.userId(), ctx.sessionId(),
                        model.provider(), model.modelId(), ctx.capability(), ctx.agentNode(),
                        inTok, outTok, totTok, latencyMs, true, isFallback, false, model.freeTier(), false,
                        null, null, candidate.routingReason()
                ));
                downstreamHandler.onCompleteResponse(completeResponse);
            }

            @Override
            public void onError(Throwable error) {
                long latencyMs = Math.max(1L, (System.nanoTime() - started) / 1_000_000L);
                LlmFailureCategory category = LlmFailureClassifier.classify(error);
                Long retryAfter = (error instanceof LlmProviderException pe) ? pe.getRetryAfterSeconds() : null;
                if (category == LlmFailureCategory.RATE_LIMIT) {
                    quotaTrackingService.recordRateLimit(model.provider(), model.modelId(), retryAfter);
                }
                healthService.recordFailure(model.provider(), model.modelId(), category, error.getMessage(), retryAfter);
                usageTrackingService.record(new AiUsageTrackingService.UsageRecord(
                        ctx.organizationId(), ctx.projectId(), ctx.userId(), ctx.sessionId(),
                        model.provider(), model.modelId(), ctx.capability(), ctx.agentNode(),
                        0, 0, 0, latencyMs, false, isFallback, category == LlmFailureCategory.RATE_LIMIT,
                        model.freeTier(), false, category, error.getMessage(), candidate.routingReason()
                ));

                // Only transparently switch streaming providers before any partial token reached the user
                if (!emittedToken.get() && category.triggersFallback() && index + 1 < candidates.size()) {
                    log.warn("Streaming LLM failed before first token; falling back provider={} model={} category={}",
                            model.provider(), model.modelId(), category);
                    attemptStreamCandidate(request, ctx, candidates, index + 1, downstreamHandler, metaListener);
                    return;
                }
                downstreamHandler.onError(error);
            }
        });
    }

    private boolean isCacheable(ExecutionContext ctx) {
        if (aiProperties.getCacheTtlSeconds() <= 0 || ctx.requireToolCalling()) {
            return false;
        }
        return ctx.capability() == TaskCapability.SIMPLE_CLASSIFICATION
                || ctx.capability() == TaskCapability.INTENT_DETECTION
                || ctx.capability() == TaskCapability.SUMMARIZATION;
    }

    private String computeCacheKey(ChatRequest request, ExecutionContext ctx) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update((ctx.capability().name() + "|" + (ctx.projectId() != null ? ctx.projectId() : "") + "|")
                    .getBytes(StandardCharsets.UTF_8));
            if (request.messages() != null) {
                md.update(request.messages().toString().getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (Exception ignored) {
            return null;
        }
    }

    private void storeCache(String key, ExecutionResult result) {
        if (responseCache.size() >= MAX_CACHE_ENTRIES) {
            responseCache.entrySet().removeIf(e -> Instant.now().isAfter(e.getValue().expiresAt()));
        }
        if (responseCache.size() < MAX_CACHE_ENTRIES) {
            responseCache.put(key, new CacheEntry(result, Instant.now().plusSeconds(aiProperties.getCacheTtlSeconds())));
        }
    }

    private void sleepWithBackoff(int attempt) {
        long baseMs = 250L * (1L << Math.min(attempt - 1, 3));
        long jitterMs = ThreadLocalRandom.current().nextLong(50L, 200L);
        try {
            Thread.sleep(baseMs + jitterMs);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    private record CacheEntry(ExecutionResult result, Instant expiresAt) {
    }
}
