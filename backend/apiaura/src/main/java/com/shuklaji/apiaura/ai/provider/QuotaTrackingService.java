package com.shuklaji.apiaura.ai.provider;

import org.springframework.stereotype.Service;

import java.net.http.HttpHeaders;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Tracks per-model free-tier quota telemetry (RPM, TPM, RPD, TPD, HTTP 429 events,
 * provider-reported remaining headers, and Retry-After cooldown windows) without hardcoding
 * brittle provider limits.
 */
@Service
public class QuotaTrackingService {

    private static final long ONE_MINUTE_MS = 60_000L;

    private final Clock clock;
    private final ConcurrentHashMap<String, ModelQuotaState> states = new ConcurrentHashMap<>();

    public QuotaTrackingService() {
        this(Clock.systemUTC());
    }

    public QuotaTrackingService(Clock clock) {
        this.clock = clock;
    }

    public record QuotaSnapshot(
            String modelKey,
            int requestsLastMinute,
            long tokensLastMinute,
            int requestsToday,
            long tokensToday,
            int rateLimitHits,
            Integer remainingRequestsHeader,
            Long remainingTokensHeader,
            Instant retryAfterUntil,
            boolean throttled
    ) {
    }

    public boolean isAvailable(LlmProviderType provider, String modelId, int estimatedTokens) {
        ModelQuotaState state = states.get(key(provider, modelId));
        if (state == null) {
            return true;
        }
        Instant now = clock.instant();
        Instant retryUntil = state.retryAfterUntil.get();
        if (retryUntil != null && now.isBefore(retryUntil)) {
            return false;
        }
        Integer remReq = state.remainingRequestsHeader.get();
        if (remReq != null && remReq <= 0 && retryUntil != null && now.isBefore(retryUntil)) {
            return false;
        }
        Long remTok = state.remainingTokensHeader.get();
        if (remTok != null && remTok > 0 && estimatedTokens > 0 && remTok < estimatedTokens && retryUntil != null && now.isBefore(retryUntil)) {
            return false;
        }
        return true;
    }

    public void recordSuccess(LlmProviderType provider, String modelId, int inputTokens, int outputTokens) {
        ModelQuotaState state = getOrCreate(provider, modelId);
        Instant now = clock.instant();
        rollDailyCountersIfNeeded(state, now);
        pruneMinuteWindow(state, now.toEpochMilli());

        int total = Math.max(0, inputTokens) + Math.max(0, outputTokens);
        state.minuteRequests.addLast(new UsageTick(now.toEpochMilli(), total));
        state.requestsToday.incrementAndGet();
        state.tokensToday.addAndGet(total);
        // Successful call clears expired cooldown
        Instant retryUntil = state.retryAfterUntil.get();
        if (retryUntil != null && !now.isBefore(retryUntil)) {
            state.retryAfterUntil.compareAndSet(retryUntil, null);
        }
    }

    public void recordRateLimit(LlmProviderType provider, String modelId, Long retryAfterSeconds) {
        ModelQuotaState state = getOrCreate(provider, modelId);
        Instant now = clock.instant();
        state.rateLimitHits.incrementAndGet();
        long backoffSeconds = (retryAfterSeconds != null && retryAfterSeconds > 0)
                ? Math.min(retryAfterSeconds, 600L)
                : 30L;
        Instant until = now.plusSeconds(backoffSeconds);
        state.retryAfterUntil.updateAndGet(prev -> (prev == null || until.isAfter(prev)) ? until : prev);
    }

    public void updateFromHeaders(LlmProviderType provider, String modelId, HttpHeaders headers) {
        if (headers == null) {
            return;
        }
        ModelQuotaState state = getOrCreate(provider, modelId);
        headers.firstValue("x-ratelimit-remaining-requests")
                .flatMap(QuotaTrackingService::parseIntSafe)
                .ifPresent(val -> {
                    state.remainingRequestsHeader.set(val);
                    if (val <= 0) {
                        Instant reset = headers.firstValue("x-ratelimit-reset-requests")
                                .flatMap(this::parseDurationReset)
                                .orElse(clock.instant().plusSeconds(30));
                        state.retryAfterUntil.updateAndGet(prev -> (prev == null || reset.isAfter(prev)) ? reset : prev);
                    }
                });
        headers.firstValue("x-ratelimit-remaining-tokens")
                .flatMap(QuotaTrackingService::parseLongSafe)
                .ifPresent(state.remainingTokensHeader::set);
    }

    public QuotaSnapshot snapshot(LlmProviderType provider, String modelId) {
        String k = key(provider, modelId);
        ModelQuotaState state = states.get(k);
        if (state == null) {
            return new QuotaSnapshot(k, 0, 0L, 0, 0L, 0, null, null, null, false);
        }
        Instant now = clock.instant();
        rollDailyCountersIfNeeded(state, now);
        pruneMinuteWindow(state, now.toEpochMilli());

        int reqMin = 0;
        long tokMin = 0;
        for (UsageTick tick : state.minuteRequests) {
            reqMin++;
            tokMin += tick.tokens;
        }
        Instant retryUntil = state.retryAfterUntil.get();
        boolean throttled = retryUntil != null && now.isBefore(retryUntil);
        return new QuotaSnapshot(
                k,
                reqMin,
                tokMin,
                state.requestsToday.get(),
                state.tokensToday.get(),
                state.rateLimitHits.get(),
                state.remainingRequestsHeader.get(),
                state.remainingTokensHeader.get(),
                throttled ? retryUntil : null,
                throttled
        );
    }

    public Map<String, QuotaSnapshot> snapshotAll() {
        Map<String, QuotaSnapshot> out = new LinkedHashMap<>();
        states.keySet().stream().sorted().forEach(k -> {
            String[] parts = k.split(":", 2);
            if (parts.length == 2) {
                LlmProviderType type = LlmProviderType.valueOf(parts[0].toUpperCase());
                out.put(k, snapshot(type, parts[1]));
            }
        });
        return out;
    }

    private ModelQuotaState getOrCreate(LlmProviderType provider, String modelId) {
        return states.computeIfAbsent(key(provider, modelId), k -> new ModelQuotaState(currentUtcDate()));
    }

    private void rollDailyCountersIfNeeded(ModelQuotaState state, Instant now) {
        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate recorded = state.day.get();
        if (!today.equals(recorded) && state.day.compareAndSet(recorded, today)) {
            state.requestsToday.set(0);
            state.tokensToday.set(0L);
        }
    }

    private void pruneMinuteWindow(ModelQuotaState state, long nowMs) {
        long cutoff = nowMs - ONE_MINUTE_MS;
        while (true) {
            UsageTick head = state.minuteRequests.peekFirst();
            if (head == null || head.epochMs >= cutoff) {
                break;
            }
            state.minuteRequests.pollFirst();
        }
    }

    private java.util.Optional<Instant> parseDurationReset(String raw) {
        if (raw == null || raw.isBlank()) {
            return java.util.Optional.empty();
        }
        String s = raw.trim().toLowerCase();
        try {
            if (s.endsWith("ms")) {
                return java.util.Optional.of(clock.instant().plusMillis((long) Double.parseDouble(s.replace("ms", ""))));
            }
            if (s.endsWith("s")) {
                return java.util.Optional.of(clock.instant().plusSeconds(Math.max(1L, (long) Math.ceil(Double.parseDouble(s.replace("s", ""))))));
            }
        } catch (NumberFormatException ignored) {
        }
        return java.util.Optional.empty();
    }

    private static java.util.Optional<Integer> parseIntSafe(String raw) {
        try {
            return java.util.Optional.of(Integer.parseInt(raw.trim()));
        } catch (Exception ignored) {
            return java.util.Optional.empty();
        }
    }

    private static java.util.Optional<Long> parseLongSafe(String raw) {
        try {
            return java.util.Optional.of(Long.parseLong(raw.trim()));
        } catch (Exception ignored) {
            return java.util.Optional.empty();
        }
    }

    private LocalDate currentUtcDate() {
        return clock.instant().atZone(ZoneOffset.UTC).toLocalDate();
    }

    private static String key(LlmProviderType provider, String modelId) {
        return provider.name().toLowerCase() + ":" + modelId;
    }

    private record UsageTick(long epochMs, int tokens) {
    }

    private static final class ModelQuotaState {
        final Deque<UsageTick> minuteRequests = new ConcurrentLinkedDeque<>();
        final AtomicReference<LocalDate> day;
        final AtomicInteger requestsToday = new AtomicInteger(0);
        final AtomicLong tokensToday = new AtomicLong(0L);
        final AtomicInteger rateLimitHits = new AtomicInteger(0);
        final AtomicReference<Integer> remainingRequestsHeader = new AtomicReference<>(null);
        final AtomicReference<Long> remainingTokensHeader = new AtomicReference<>(null);
        final AtomicReference<Instant> retryAfterUntil = new AtomicReference<>(null);

        ModelQuotaState(LocalDate initialDay) {
            this.day = new AtomicReference<>(initialDay);
        }
    }
}
