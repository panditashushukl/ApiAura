package com.shuklaji.apiaura.ai.provider;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Dynamically ranks eligible Groq and Google Gemini models by task capability, provider affinity,
 * coding/reasoning scores, latency tier, live health (circuit breaker), and free-tier quota headroom.
 */
@Service
@RequiredArgsConstructor
public class ModelRoutingService {

    private static final Map<TaskCapability, LlmProviderType> PREFERRED_PROVIDER = new EnumMap<>(TaskCapability.class);

    static {
        PREFERRED_PROVIDER.put(TaskCapability.SIMPLE_CLASSIFICATION, LlmProviderType.GROQ);
        PREFERRED_PROVIDER.put(TaskCapability.INTENT_DETECTION, LlmProviderType.GROQ);
        PREFERRED_PROVIDER.put(TaskCapability.SUMMARIZATION, LlmProviderType.GROQ);
        PREFERRED_PROVIDER.put(TaskCapability.API_ANALYSIS, LlmProviderType.GROQ);
        PREFERRED_PROVIDER.put(TaskCapability.TEST_GENERATION, LlmProviderType.GROQ);
        PREFERRED_PROVIDER.put(TaskCapability.CODE_EXPLANATION, LlmProviderType.GROQ);
        PREFERRED_PROVIDER.put(TaskCapability.TOOL_CALLING, LlmProviderType.GROQ);

        PREFERRED_PROVIDER.put(TaskCapability.CODE_ANALYSIS, LlmProviderType.GEMINI);
        PREFERRED_PROVIDER.put(TaskCapability.CODE_GENERATION, LlmProviderType.GEMINI);
        PREFERRED_PROVIDER.put(TaskCapability.SECURITY_ANALYSIS, LlmProviderType.GEMINI);
        PREFERRED_PROVIDER.put(TaskCapability.COMPLEX_REASONING, LlmProviderType.GEMINI);
        PREFERRED_PROVIDER.put(TaskCapability.FINAL_SYNTHESIS, LlmProviderType.GEMINI);
    }

    private final ModelRegistry modelRegistry;
    private final ProviderHealthService healthService;
    private final QuotaTrackingService quotaTrackingService;

    public record RoutingCandidate(
            ModelDescriptor model,
            int score,
            String routingReason
    ) {
    }

    public List<RoutingCandidate> route(
            TaskCapability capability,
            boolean requireToolCalling,
            boolean requireStreaming,
            boolean requireStructuredOutput,
            int estimatedInputTokens
    ) {
        List<ModelDescriptor> eligible = modelRegistry.eligibleModels(
                capability,
                requireToolCalling,
                requireStreaming,
                requireStructuredOutput,
                estimatedInputTokens
        );

        LlmProviderType preferred = PREFERRED_PROVIDER.getOrDefault(capability, LlmProviderType.GEMINI);

        return eligible.stream()
                .filter(m -> healthService.isHealthy(m.provider(), m.modelId()))
                .filter(m -> quotaTrackingService.isAvailable(m.provider(), m.modelId(), estimatedInputTokens))
                .map(m -> scoreCandidate(m, capability, preferred, estimatedInputTokens))
                .sorted(Comparator.comparingInt(RoutingCandidate::score).reversed())
                .toList();
    }

    public List<ModelDescriptor> allRegisteredModels() {
        return modelRegistry.allModels();
    }

    private RoutingCandidate scoreCandidate(
            ModelDescriptor m,
            TaskCapability capability,
            LlmProviderType preferred,
            int estimatedInputTokens
    ) {
        int score = 0;
        StringBuilder reason = new StringBuilder();

        if (m.freeTier()) {
            score += 40;
            reason.append("free-tier");
        }
        if (m.provider() == preferred) {
            score += 25;
            if (!reason.isEmpty()) reason.append(", ");
            reason.append("preferred for ").append(capability.name().toLowerCase());
        } else {
            if (!reason.isEmpty()) reason.append(", ");
            reason.append("cross-provider fallback candidate");
        }

        // Capability-weighted quality scoring
        switch (capability) {
            case SIMPLE_CLASSIFICATION, INTENT_DETECTION, SUMMARIZATION -> {
                score += "FAST".equals(m.latencyTier()) ? 30 : 10;
                // Prefer compact fast model over larger 70B model to conserve quota
                if (m.modelId().contains("8b") || m.modelId().contains("instant")) {
                    score += 18;
                }
            }
            case CODE_GENERATION, CODE_ANALYSIS, CODE_EXPLANATION -> {
                score += m.codingScore() / 2;
                if (m.provider() == LlmProviderType.GEMINI && estimatedInputTokens > 16_000) {
                    score += 20;
                }
            }
            case SECURITY_ANALYSIS, COMPLEX_REASONING -> score += m.reasoningScore() / 2;
            case TEST_GENERATION, API_ANALYSIS, TOOL_CALLING -> {
                score += (m.codingScore() / 4) + ("FAST".equals(m.latencyTier()) ? 15 : 8);
            }
            case FINAL_SYNTHESIS -> score += (m.reasoningScore() + m.codingScore()) / 4;
        }

        // Penalize models approaching high minute utilization to spread load smoothly
        QuotaTrackingService.QuotaSnapshot quota = quotaTrackingService.snapshot(m.provider(), m.modelId());
        if (quota.requestsLastMinute() > 0) {
            score -= Math.min(20, quota.requestsLastMinute());
        }

        return new RoutingCandidate(m, score, reason.toString());
    }
}
