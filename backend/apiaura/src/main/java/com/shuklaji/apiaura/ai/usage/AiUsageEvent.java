package com.shuklaji.apiaura.ai.usage;

import com.shuklaji.apiaura.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "ai_usage_events")
public class AiUsageEvent extends BaseEntity {

    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "session_id")
    private UUID sessionId;

    @Column(nullable = false, length = 30)
    private String provider;

    @Column(name = "model_id", nullable = false, length = 120)
    private String modelId;

    @Column(name = "task_capability", nullable = false, length = 50)
    private String taskCapability;

    @Column(name = "agent_node", length = 80)
    private String agentNode;

    @Column(name = "prompt_tokens", nullable = false)
    private int promptTokens = 0;

    @Column(name = "completion_tokens", nullable = false)
    private int completionTokens = 0;

    @Column(name = "total_tokens", nullable = false)
    private int totalTokens = 0;

    @Column(name = "latency_ms", nullable = false)
    private long latencyMs = 0L;

    @Column(nullable = false)
    private boolean success = false;

    @Column(name = "fallback_used", nullable = false)
    private boolean fallbackUsed = false;

    @Column(name = "rate_limited", nullable = false)
    private boolean rateLimited = false;

    @Column(name = "free_tier", nullable = false)
    private boolean freeTier = true;

    @Column(name = "cache_hit", nullable = false)
    private boolean cacheHit = false;

    @Column(name = "error_category", length = 40)
    private String errorCategory;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "routing_reason", length = 250)
    private String routingReason;

    @Column(name = "trace_id", length = 64)
    private String traceId;
}
