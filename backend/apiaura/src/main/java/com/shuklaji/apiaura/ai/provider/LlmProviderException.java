package com.shuklaji.apiaura.ai.provider;

import lombok.Getter;

/**
 * Structured provider exception carrying failure category, HTTP status, and Retry-After hints.
 */
@Getter
public class LlmProviderException extends RuntimeException {

    private final LlmProviderType provider;
    private final String modelId;
    private final LlmFailureCategory category;
    private final int httpStatus;
    private final Long retryAfterSeconds;

    public LlmProviderException(
            LlmProviderType provider,
            String modelId,
            LlmFailureCategory category,
            int httpStatus,
            Long retryAfterSeconds,
            String message,
            Throwable cause
    ) {
        super(message, cause);
        this.provider = provider;
        this.modelId = modelId;
        this.category = category;
        this.httpStatus = httpStatus;
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public LlmProviderException(
            LlmProviderType provider,
            String modelId,
            LlmFailureCategory category,
            int httpStatus,
            Long retryAfterSeconds,
            String message
    ) {
        this(provider, modelId, category, httpStatus, retryAfterSeconds, message, null);
    }
}
