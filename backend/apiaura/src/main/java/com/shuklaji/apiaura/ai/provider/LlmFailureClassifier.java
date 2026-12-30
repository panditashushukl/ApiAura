package com.shuklaji.apiaura.ai.provider;

import java.net.http.HttpTimeoutException;
import java.util.Locale;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Classifies exceptions and HTTP status codes from Groq and Google Gemini into canonical categories.
 */
public final class LlmFailureClassifier {

    private static final Pattern RETRY_AFTER_TEXT = Pattern.compile("retry\\s*(?:in|after)\\s*(\\d+(?:\\.\\d+)?)\\s*s?", Pattern.CASE_INSENSITIVE);

    private LlmFailureClassifier() {
    }

    public static LlmFailureCategory classifyHttpStatus(int statusCode, String body) {
        String lower = body != null ? body.toLowerCase(Locale.ROOT) : "";
        if (statusCode == 429 || lower.contains("rate_limit") || lower.contains("quota") || lower.contains("resource_exhausted")) {
            return LlmFailureCategory.RATE_LIMIT;
        }
        if (statusCode == 401 || statusCode == 403 || lower.contains("invalid_api_key") || lower.contains("api key not valid")) {
            return LlmFailureCategory.AUTH_FAILURE;
        }
        if (statusCode == 404 || lower.contains("model_not_found") || lower.contains("model is not found") || lower.contains("decommissioned")) {
            return LlmFailureCategory.INVALID_MODEL;
        }
        if (statusCode == 408 || statusCode == 504) {
            return LlmFailureCategory.TIMEOUT;
        }
        if (statusCode == 413 || lower.contains("context_length") || lower.contains("maximum context") || lower.contains("token limit")) {
            return LlmFailureCategory.CONTEXT_WINDOW;
        }
        if (statusCode >= 500 && statusCode <= 599) {
            return LlmFailureCategory.TEMPORARY_OUTAGE;
        }
        if (statusCode == 400) {
            return LlmFailureCategory.INVALID_REQUEST;
        }
        return LlmFailureCategory.UNKNOWN;
    }

    public static LlmFailureCategory classify(Throwable throwable) {
        if (throwable == null) {
            return LlmFailureCategory.UNKNOWN;
        }
        if (throwable instanceof LlmProviderException providerEx) {
            return providerEx.getCategory();
        }
        if (throwable instanceof HttpTimeoutException || throwable instanceof TimeoutException) {
            return LlmFailureCategory.TIMEOUT;
        }
        String msg = throwable.getMessage() != null ? throwable.getMessage().toLowerCase(Locale.ROOT) : "";
        if (msg.contains("429") || msg.contains("rate limit") || msg.contains("rate_limit")
                || msg.contains("quota") || msg.contains("resource_exhausted") || msg.contains("too many requests")) {
            return LlmFailureCategory.RATE_LIMIT;
        }
        if (msg.contains("401") || msg.contains("403") || msg.contains("invalid api key")
                || msg.contains("api_key_invalid") || msg.contains("unauthorized") || msg.contains("unauthenticated")) {
            return LlmFailureCategory.AUTH_FAILURE;
        }
        if (msg.contains("model not found") || msg.contains("model_not_found") || msg.contains("404") || msg.contains("decommissioned")) {
            return LlmFailureCategory.INVALID_MODEL;
        }
        if (msg.contains("context length") || msg.contains("context_length") || msg.contains("too large") || msg.contains("413")) {
            return LlmFailureCategory.CONTEXT_WINDOW;
        }
        if (msg.contains("timeout") || msg.contains("timed out")) {
            return LlmFailureCategory.TIMEOUT;
        }
        if (msg.contains("503") || msg.contains("502") || msg.contains("500") || msg.contains("overloaded")
                || msg.contains("unavailable") || msg.contains("connection reset")) {
            return LlmFailureCategory.TEMPORARY_OUTAGE;
        }
        if (throwable.getCause() != null && throwable.getCause() != throwable) {
            return classify(throwable.getCause());
        }
        return LlmFailureCategory.UNKNOWN;
    }

    public static Long extractRetryAfterSeconds(String retryAfterHeader, String body) {
        if (retryAfterHeader != null && !retryAfterHeader.isBlank()) {
            try {
                return Math.max(1L, Math.round(Double.parseDouble(retryAfterHeader.trim())));
            } catch (NumberFormatException ignored) {
            }
        }
        if (body != null && !body.isBlank()) {
            Matcher matcher = RETRY_AFTER_TEXT.matcher(body);
            if (matcher.find()) {
                try {
                    return Math.max(1L, (long) Math.ceil(Double.parseDouble(matcher.group(1))));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return null;
    }
}
