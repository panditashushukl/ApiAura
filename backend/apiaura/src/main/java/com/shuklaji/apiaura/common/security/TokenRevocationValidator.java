package com.shuklaji.apiaura.common.security;

import java.time.Instant;
import java.util.UUID;

/**
 * Extension point for validating and recording revoked access tokens (by {@code jti} or user-wide cutoff).
 */
public interface TokenRevocationValidator {

    /**
     * Checks whether a token with the given {@code jti} or user issuance timestamp has been revoked.
     */
    boolean isRevoked(String tokenId, UUID userId, Instant issuedAt);

    /**
     * Revokes a specific token until its natural expiration timestamp.
     */
    void revokeToken(String tokenId, Instant expiresAt);

    /**
     * Revokes all tokens for a user issued at or before {@code revokedBefore}.
     */
    void revokeAllUserTokens(UUID userId, Instant revokedBefore);
}
