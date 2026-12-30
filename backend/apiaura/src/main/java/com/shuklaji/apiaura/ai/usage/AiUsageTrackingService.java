package com.shuklaji.apiaura.ai.usage;

import com.shuklaji.apiaura.ai.provider.LlmFailureCategory;
import com.shuklaji.apiaura.ai.provider.LlmProviderType;
import com.shuklaji.apiaura.ai.provider.ModelDescriptor;
import com.shuklaji.apiaura.ai.provider.ModelRegistry;
import com.shuklaji.apiaura.ai.provider.ProviderHealthService;
import com.shuklaji.apiaura.ai.provider.QuotaTrackingService;
import com.shuklaji.apiaura.ai.provider.TaskCapability;
import com.shuklaji.apiaura.common.response.PageResponse;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Persists dual-provider LLM usage events and serves aggregated telemetry for the internal
 * AI usage & provider health dashboard. Never logs API keys, prompts, or hidden reasoning.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AiUsageTrackingService {

    private final AiUsageEventRepository eventRepository;
    private final ModelRegistry modelRegistry;
    private final ProviderHealthService healthService;
    private final QuotaTrackingService quotaTrackingService;

    public record UsageRecord(
            UUID organizationId,
            UUID projectId,
            UUID userId,
            UUID sessionId,
            LlmProviderType provider,
            String modelId,
            TaskCapability capability,
            String agentNode,
            int promptTokens,
            int completionTokens,
            int totalTokens,
            long latencyMs,
            boolean success,
            boolean fallbackUsed,
            boolean rateLimited,
            boolean freeTier,
            boolean cacheHit,
            LlmFailureCategory errorCategory,
            String errorMessage,
            String routingReason
    ) {
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(UsageRecord rec) {
        try {
            AiUsageEvent event = new AiUsageEvent();
            event.setOrganizationId(rec.organizationId());
            event.setProjectId(rec.projectId());
            event.setUserId(rec.userId());
            event.setSessionId(rec.sessionId());
            event.setProvider(rec.provider() != null ? rec.provider().name() : "UNKNOWN");
            event.setModelId(rec.modelId() != null ? rec.modelId() : "unknown");
            event.setTaskCapability(rec.capability() != null ? rec.capability().name() : "FINAL_SYNTHESIS");
            event.setAgentNode(rec.agentNode());
            event.setPromptTokens(Math.max(0, rec.promptTokens()));
            event.setCompletionTokens(Math.max(0, rec.completionTokens()));
            event.setTotalTokens(Math.max(0, rec.totalTokens()));
            event.setLatencyMs(Math.max(0L, rec.latencyMs()));
            event.setSuccess(rec.success());
            event.setFallbackUsed(rec.fallbackUsed());
            event.setRateLimited(rec.rateLimited());
            event.setFreeTier(rec.freeTier());
            event.setCacheHit(rec.cacheHit());
            event.setErrorCategory(rec.errorCategory() != null ? rec.errorCategory().name() : null);
            event.setErrorMessage(sanitizeError(rec.errorMessage()));
            event.setRoutingReason(truncate(rec.routingReason(), 240));
            event.setTraceId(MDC.get("traceId"));
            eventRepository.save(event);
        } catch (Exception ex) {
            // Telemetry persistence must never break live AI responses
            log.debug("Failed to persist AI usage event: {}", ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public AiUsageSummaryResponse getSummary(int windowHours) {
        int clampedHours = Math.min(Math.max(windowHours, 1), 24 * 30);
        Instant since = Instant.now().minus(clampedHours, ChronoUnit.HOURS);
        List<AiUsageEvent> events = eventRepository.findAllByCreatedAtAfterOrderByCreatedAtDesc(since);

        long total = events.size();
        long groq = events.stream().filter(e -> "GROQ".equalsIgnoreCase(e.getProvider())).count();
        long gemini = events.stream().filter(e -> "GEMINI".equalsIgnoreCase(e.getProvider())).count();
        long totalTokens = events.stream().mapToLong(AiUsageEvent::getTotalTokens).sum();
        long freeTier = events.stream().filter(AiUsageEvent::isFreeTier).count();
        long paidTier = total - freeTier;
        long successes = events.stream().filter(AiUsageEvent::isSuccess).count();
        long fallbacks = events.stream().filter(AiUsageEvent::isFallbackUsed).count();
        long rateLimited = events.stream().filter(AiUsageEvent::isRateLimited).count();
        long cacheHits = events.stream().filter(AiUsageEvent::isCacheHit).count();
        double avgLatency = total == 0 ? 0.0 : events.stream().mapToLong(AiUsageEvent::getLatencyMs).average().orElse(0.0);

        Map<String, Long> providerDist = new LinkedHashMap<>();
        providerDist.put("GROQ", groq);
        providerDist.put("GEMINI", gemini);

        List<AiUsageSummaryResponse.ModelMetric> modelMetrics = events.stream()
                .collect(Collectors.groupingBy(e -> e.getProvider() + "|" + e.getModelId()))
                .values().stream()
                .map(group -> {
                    AiUsageEvent first = group.get(0);
                    long gSize = group.size();
                    long gOk = group.stream().filter(AiUsageEvent::isSuccess).count();
                    return AiUsageSummaryResponse.ModelMetric.builder()
                            .provider(first.getProvider())
                            .modelId(first.getModelId())
                            .requests(gSize)
                            .tokens(group.stream().mapToLong(AiUsageEvent::getTotalTokens).sum())
                            .averageLatencyMs(round2(group.stream().mapToLong(AiUsageEvent::getLatencyMs).average().orElse(0.0)))
                            .successRate(gSize == 0 ? 0.0 : round2((gOk * 100.0) / gSize))
                            .freeTier(first.isFreeTier())
                            .build();
                })
                .sorted((a, b) -> Long.compare(b.getRequests(), a.getRequests()))
                .toList();

        List<AiUsageSummaryResponse.AgentNodeMetric> nodeMetrics = events.stream()
                .filter(e -> e.getAgentNode() != null && !e.getAgentNode().isBlank())
                .collect(Collectors.groupingBy(AiUsageEvent::getAgentNode))
                .entrySet().stream()
                .map(entry -> AiUsageSummaryResponse.AgentNodeMetric.builder()
                        .agentNode(entry.getKey())
                        .executions(entry.getValue().size())
                        .averageDurationMs(round2(entry.getValue().stream().mapToLong(AiUsageEvent::getLatencyMs).average().orElse(0.0)))
                        .build())
                .toList();

        return AiUsageSummaryResponse.builder()
                .windowHours(clampedHours)
                .freeTierOnly(modelRegistry.isFreeTierOnly())
                .totalRequests(total)
                .groqRequests(groq)
                .geminiRequests(gemini)
                .totalTokens(totalTokens)
                .freeTierRequests(freeTier)
                .paidTierRequests(paidTier)
                .averageLatencyMs(round2(avgLatency))
                .successRate(total == 0 ? 100.0 : round2((successes * 100.0) / total))
                .fallbackCount(fallbacks)
                .rateLimitEvents(rateLimited)
                .cacheHitRate(total == 0 ? 0.0 : round2((cacheHits * 100.0) / total))
                .providerDistribution(providerDist)
                .modelDistribution(modelMetrics)
                .agentNodeMetrics(nodeMetrics)
                .build();
    }

    @Transactional(readOnly = true)
    public PageResponse<AiUsageEventResponse> getEventsPaged(
            String provider,
            String modelId,
            Boolean success,
            Boolean fallbackUsed,
            Boolean rateLimited,
            int page,
            int size
    ) {
        int clampedSize = Math.min(Math.max(size, 1), 100);
        PageRequest pageable = PageRequest.of(
                Math.max(page, 0),
                clampedSize,
                Sort.by(new Sort.Order(Sort.Direction.DESC, "createdAt"), new Sort.Order(Sort.Direction.DESC, "id"))
        );

        Specification<AiUsageEvent> spec = (root, query, cb) -> {
            List<Predicate> preds = new ArrayList<>();
            if (provider != null && !provider.isBlank()) {
                preds.add(cb.equal(cb.upper(root.get("provider")), provider.trim().toUpperCase(Locale.ROOT)));
            }
            if (modelId != null && !modelId.isBlank()) {
                preds.add(cb.like(cb.lower(root.get("modelId")), "%" + modelId.trim().toLowerCase(Locale.ROOT) + "%"));
            }
            if (success != null) {
                preds.add(cb.equal(root.get("success"), success));
            }
            if (fallbackUsed != null) {
                preds.add(cb.equal(root.get("fallbackUsed"), fallbackUsed));
            }
            if (rateLimited != null) {
                preds.add(cb.equal(root.get("rateLimited"), rateLimited));
            }
            return cb.and(preds.toArray(Predicate[]::new));
        };

        Page<AiUsageEvent> result = eventRepository.findAll(spec, pageable);
        return PageResponse.<AiUsageEventResponse>builder()
                .content(result.getContent().stream().map(AiUsageEventResponse::fromEntity).toList())
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .first(result.isFirst())
                .last(result.isLast())
                .build();
    }

    public ProviderHealthResponse getProviderHealth() {
        List<ProviderHealthResponse.ModelHealthItem> items = modelRegistry.allModels().stream()
                .map(this::toHealthItem)
                .toList();
        return ProviderHealthResponse.builder()
                .freeTierOnly(modelRegistry.isFreeTierOnly())
                .models(items)
                .build();
    }

    private ProviderHealthResponse.ModelHealthItem toHealthItem(ModelDescriptor m) {
        ProviderHealthService.HealthSnapshot h = healthService.snapshot(m.provider(), m.modelId());
        QuotaTrackingService.QuotaSnapshot q = quotaTrackingService.snapshot(m.provider(), m.modelId());
        return ProviderHealthResponse.ModelHealthItem.builder()
                .provider(m.provider())
                .modelId(m.modelId())
                .displayName(m.displayName())
                .enabled(m.enabled())
                .freeTier(m.freeTier())
                .latencyTier(m.latencyTier())
                .circuitState(h.state())
                .consecutiveFailures(h.consecutiveFailures())
                .totalSuccesses(h.totalSuccesses())
                .totalFailures(h.totalFailures())
                .lastFailureCategory(h.lastFailureCategory())
                .lastErrorMessage(h.lastErrorMessage())
                .openUntil(h.openUntil())
                .requestsLastMinute(q.requestsLastMinute())
                .tokensLastMinute(q.tokensLastMinute())
                .requestsToday(q.requestsToday())
                .tokensToday(q.tokensToday())
                .rateLimitHits(q.rateLimitHits())
                .remainingRequestsHeader(q.remainingRequestsHeader())
                .remainingTokensHeader(q.remainingTokensHeader())
                .retryAfterUntil(q.retryAfterUntil())
                .throttled(q.throttled())
                .build();
    }

    private static String sanitizeError(String raw) {
        if (raw == null) return null;
        // Strip anything resembling API keys before storing telemetry
        String cleaned = raw.replaceAll("(gsk_|AIza)[A-Za-z0-9_-]{8,}", "***REDACTED***");
        return truncate(cleaned, 480);
    }

    private static String truncate(String raw, int max) {
        if (raw == null) return null;
        return raw.length() <= max ? raw : raw.substring(0, max);
    }

    private static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }
}
