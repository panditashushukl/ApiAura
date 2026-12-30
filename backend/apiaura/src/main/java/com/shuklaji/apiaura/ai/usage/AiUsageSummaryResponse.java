package com.shuklaji.apiaura.ai.usage;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
@Builder
@AllArgsConstructor
public class AiUsageSummaryResponse {

    private int windowHours;
    private boolean freeTierOnly;
    private long totalRequests;
    private long groqRequests;
    private long geminiRequests;
    private long totalTokens;
    private long freeTierRequests;
    private long paidTierRequests;
    private double averageLatencyMs;
    private double successRate;
    private long fallbackCount;
    private long rateLimitEvents;
    private double cacheHitRate;
    private Map<String, Long> providerDistribution;
    private List<ModelMetric> modelDistribution;
    private List<AgentNodeMetric> agentNodeMetrics;

    @Getter
    @Builder
    @AllArgsConstructor
    public static class ModelMetric {
        private String provider;
        private String modelId;
        private long requests;
        private long tokens;
        private double averageLatencyMs;
        private double successRate;
        private boolean freeTier;
    }

    @Getter
    @Builder
    @AllArgsConstructor
    public static class AgentNodeMetric {
        private String agentNode;
        private long executions;
        private double averageDurationMs;
    }
}
