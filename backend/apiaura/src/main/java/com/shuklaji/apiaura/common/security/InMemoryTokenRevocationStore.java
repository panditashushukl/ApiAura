package com.shuklaji.apiaura.common.security;

import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe, self-pruning in-memory revocation store for access token {@code jti} and per-user cutoffs.
 * Can be replaced by a Redis or database-backed {@link TokenRevocationValidator} bean in multi-instance deployments.
 */
public class InMemoryTokenRevocationStore implements TokenRevocationValidator {

    private static final int PRUNE_THRESHOLD = 1024;

    private final Map<String, Instant> revokedTokens = new ConcurrentHashMap<>();
    private final Map<UUID, Instant> userRevokedBefore = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryTokenRevocationStore() {
        this(Clock.systemUTC());
    }

    public InMemoryTokenRevocationStore(Clock clock) {
        this.clock = clock;
    }

    @Override
    public boolean isRevoked(String tokenId, UUID userId, Instant issuedAt) {
        Instant now = clock.instant();

        if (StringUtils.hasText(tokenId)) {
            Instant expiresAt = revokedTokens.get(tokenId);
            if (expiresAt != null) {
                if (expiresAt.isAfter(now)) {
                    return true;
                }
                revokedTokens.remove(tokenId, expiresAt);
            }
        }

        if (userId != null) {
            Instant revokedBefore = userRevokedBefore.get(userId);
            if (revokedBefore != null && (issuedAt == null || !issuedAt.isAfter(revokedBefore))) {
                return true;
            }
        }

        return false;
    }

    @Override
    public void revokeToken(String tokenId, Instant expiresAt) {
        if (!StringUtils.hasText(tokenId) || expiresAt == null) {
            return;
        }
        Instant now = clock.instant();
        if (!expiresAt.isAfter(now)) {
            return;
        }
        if (revokedTokens.size() >= PRUNE_THRESHOLD) {
            pruneExpiredTokens(now);
        }
        revokedTokens.put(tokenId, expiresAt);
    }

    @Override
    public void revokeAllUserTokens(UUID userId, Instant revokedBefore) {
        if (userId == null || revokedBefore == null) {
            return;
        }
        userRevokedBefore.merge(userId, revokedBefore,
                (existing, incoming) -> incoming.isAfter(existing) ? incoming : existing);
    }

    private void pruneExpiredTokens(Instant now) {
        revokedTokens.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
    }
}
