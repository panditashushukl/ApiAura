package com.shuklaji.apiaura.ai.provider;

import com.shuklaji.apiaura.ai.config.AiProperties;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Per-model circuit breaker and health tracker distinguishing transient outages, rate limits,
 * permanent authentication errors, and missing/decommissioned models.
 */
@Service
public class ProviderHealthService {

    public enum CircuitState {
        CLOSED,
        OPEN,
        HALF_OPEN
    }

    public record HealthSnapshot(
            String modelKey,
            CircuitState state,
            int consecutiveFailures,
            int totalSuccesses,
            int totalFailures,
            LlmFailureCategory lastFailureCategory,
            String lastErrorMessage,
            Instant openUntil,
            Instant lastSuccessAt,
            Instant lastFailureAt
    ) {
    }

    private final AiProperties aiProperties;
    private final Clock clock;
    private final ConcurrentHashMap<String, CircuitEntry> entries = new ConcurrentHashMap<>();

    @org.springframework.beans.factory.annotation.Autowired
    public ProviderHealthService(AiProperties aiProperties) {
        this(aiProperties, Clock.systemUTC());
    }

    public ProviderHealthService(AiProperties aiProperties, Clock clock) {
        this.aiProperties = aiProperties;
        this.clock = clock;
    }

    public boolean isHealthy(LlmProviderType provider, String modelId) {
        CircuitEntry entry = entries.get(key(provider, modelId));
        if (entry == null) {
            return true;
        }
        CircuitState state = entry.state.get();
        if (state == CircuitState.CLOSED) {
            return true;
        }
        Instant openUntil = entry.openUntil.get();
        if (state == CircuitState.OPEN && openUntil != null && !clock.instant().isBefore(openUntil)) {
            entry.state.compareAndSet(CircuitState.OPEN, CircuitState.HALF_OPEN);
            return true;
        }
        return state == CircuitState.HALF_OPEN;
    }

    public void recordSuccess(LlmProviderType provider, String modelId) {
        CircuitEntry entry = entries.computeIfAbsent(key(provider, modelId), k -> new CircuitEntry());
        entry.totalSuccesses.incrementAndGet();
        entry.consecutiveFailures.set(0);
        entry.state.set(CircuitState.CLOSED);
        entry.openUntil.set(null);
        entry.lastSuccessAt.set(clock.instant());
    }

    public void recordFailure(
            LlmProviderType provider,
            String modelId,
            LlmFailureCategory category,
            String errorMessage,
            Long retryAfterSeconds
    ) {
        CircuitEntry entry = entries.computeIfAbsent(key(provider, modelId), k -> new CircuitEntry());
        Instant now = clock.instant();
        entry.totalFailures.incrementAndGet();
        entry.lastFailureAt.set(now);
        entry.lastFailureCategory.set(category);
        entry.lastErrorMessage.set(truncate(errorMessage, 240));

        int streak = entry.consecutiveFailures.incrementAndGet();
        if (category == LlmFailureCategory.AUTH_FAILURE || category == LlmFailureCategory.INVALID_MODEL) {
            // Permanent errors open the circuit immediately for an extended cooldown
            entry.state.set(CircuitState.OPEN);
            entry.openUntil.set(now.plusSeconds(Math.max(aiProperties.getCircuitBreakerOpenSeconds() * 5, 300L)));
            return;
        }

        if (category == LlmFailureCategory.RATE_LIMIT) {
            long cooldown = (retryAfterSeconds != null && retryAfterSeconds > 0)
                    ? Math.min(retryAfterSeconds, 600L)
                    : Math.max(aiProperties.getCircuitBreakerOpenSeconds(), 30L);
            entry.state.set(CircuitState.OPEN);
            entry.openUntil.set(now.plusSeconds(cooldown));
            return;
        }

        if (streak >= aiProperties.getCircuitBreakerFailureThreshold()) {
            entry.state.set(CircuitState.OPEN);
            entry.openUntil.set(now.plusSeconds(aiProperties.getCircuitBreakerOpenSeconds()));
        }
    }

    public HealthSnapshot snapshot(LlmProviderType provider, String modelId) {
        String k = key(provider, modelId);
        CircuitEntry entry = entries.get(k);
        if (entry == null) {
            return new HealthSnapshot(k, CircuitState.CLOSED, 0, 0, 0, null, null, null, null, null);
        }
        CircuitState state = entry.state.get();
        Instant openUntil = entry.openUntil.get();
        if (state == CircuitState.OPEN && openUntil != null && !clock.instant().isBefore(openUntil)) {
            state = CircuitState.HALF_OPEN;
        }
        return new HealthSnapshot(
                k,
                state,
                entry.consecutiveFailures.get(),
                entry.totalSuccesses.get(),
                entry.totalFailures.get(),
                entry.lastFailureCategory.get(),
                entry.lastErrorMessage.get(),
                openUntil,
                entry.lastSuccessAt.get(),
                entry.lastFailureAt.get()
        );
    }

    public Map<String, HealthSnapshot> snapshotAll() {
        Map<String, HealthSnapshot> out = new LinkedHashMap<>();
        entries.keySet().stream().sorted().forEach(k -> {
            String[] parts = k.split(":", 2);
            if (parts.length == 2) {
                out.put(k, snapshot(LlmProviderType.valueOf(parts[0].toUpperCase()), parts[1]));
            }
        });
        return out;
    }

    private static String truncate(String raw, int max) {
        if (raw == null) return null;
        return raw.length() <= max ? raw : raw.substring(0, max);
    }

    private static String key(LlmProviderType provider, String modelId) {
        return provider.name().toLowerCase() + ":" + modelId;
    }

    private static final class CircuitEntry {
        final AtomicReference<CircuitState> state = new AtomicReference<>(CircuitState.CLOSED);
        final AtomicInteger consecutiveFailures = new AtomicInteger(0);
        final AtomicInteger totalSuccesses = new AtomicInteger(0);
        final AtomicInteger totalFailures = new AtomicInteger(0);
        final AtomicReference<LlmFailureCategory> lastFailureCategory = new AtomicReference<>(null);
        final AtomicReference<String> lastErrorMessage = new AtomicReference<>(null);
        final AtomicReference<Instant> openUntil = new AtomicReference<>(null);
        final AtomicReference<Instant> lastSuccessAt = new AtomicReference<>(null);
        final AtomicReference<Instant> lastFailureAt = new AtomicReference<>(null);
    }
}
