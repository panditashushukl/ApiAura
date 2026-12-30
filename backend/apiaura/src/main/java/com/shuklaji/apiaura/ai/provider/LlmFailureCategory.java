package com.shuklaji.apiaura.ai.provider;

/**
 * Canonical failure classification across providers so retry/fallback logic never retries
 * permanent auth or invalid-model errors indefinitely.
 */
public enum LlmFailureCategory {
    RATE_LIMIT,
    TEMPORARY_OUTAGE,
    AUTH_FAILURE,
    INVALID_MODEL,
    INVALID_REQUEST,
    CONTEXT_WINDOW,
    TIMEOUT,
    CAPABILITY_MISMATCH,
    UNKNOWN;

    public boolean isRetryable() {
        return this == TEMPORARY_OUTAGE || this == TIMEOUT;
    }

    public boolean triggersFallback() {
        return this != INVALID_REQUEST;
    }
}
