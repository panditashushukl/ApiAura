package com.shuklaji.apiaura.ai.usage;

import com.shuklaji.apiaura.ai.provider.LlmFailureCategory;
import com.shuklaji.apiaura.ai.provider.LlmProviderType;
import com.shuklaji.apiaura.ai.provider.ProviderHealthService;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;

@Getter
@Builder
@AllArgsConstructor
public class ProviderHealthResponse {

    private boolean freeTierOnly;
    private List<ModelHealthItem> models;

    @Getter
    @Builder
    @AllArgsConstructor
    public static class ModelHealthItem {
        private LlmProviderType provider;
        private String modelId;
        private String displayName;
        private boolean enabled;
        private boolean freeTier;
        private String latencyTier;
        private ProviderHealthService.CircuitState circuitState;
        private int consecutiveFailures;
        private int totalSuccesses;
        private int totalFailures;
        private LlmFailureCategory lastFailureCategory;
        private String lastErrorMessage;
        private Instant openUntil;
        private int requestsLastMinute;
        private long tokensLastMinute;
        private int requestsToday;
        private long tokensToday;
        private int rateLimitHits;
        private Integer remainingRequestsHeader;
        private Long remainingTokensHeader;
        private Instant retryAfterUntil;
        private boolean throttled;
    }
}
