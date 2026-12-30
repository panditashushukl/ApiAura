package com.shuklaji.apiaura.ai.usage;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor
public class AiUsageEventResponse {

    private UUID id;
    private UUID projectId;
    private UUID sessionId;
    private String provider;
    private String modelId;
    private String taskCapability;
    private String agentNode;
    private int promptTokens;
    private int completionTokens;
    private int totalTokens;
    private long latencyMs;
    private boolean success;
    private boolean fallbackUsed;
    private boolean rateLimited;
    private boolean freeTier;
    private boolean cacheHit;
    private String errorCategory;
    private String routingReason;
    private String traceId;
    private Instant createdAt;

    public static AiUsageEventResponse fromEntity(AiUsageEvent e) {
        return AiUsageEventResponse.builder()
                .id(e.getId())
                .projectId(e.getProjectId())
                .sessionId(e.getSessionId())
                .provider(e.getProvider())
                .modelId(e.getModelId())
                .taskCapability(e.getTaskCapability())
                .agentNode(e.getAgentNode())
                .promptTokens(e.getPromptTokens())
                .completionTokens(e.getCompletionTokens())
                .totalTokens(e.getTotalTokens())
                .latencyMs(e.getLatencyMs())
                .success(e.isSuccess())
                .fallbackUsed(e.isFallbackUsed())
                .rateLimited(e.isRateLimited())
                .freeTier(e.isFreeTier())
                .cacheHit(e.isCacheHit())
                .errorCategory(e.getErrorCategory())
                .routingReason(e.getRoutingReason())
                .traceId(e.getTraceId())
                .createdAt(e.getCreatedAt())
                .build();
    }
}
