package com.shuklaji.apiaura.common.security;

import java.time.Instant;
import java.util.UUID;

/**
 * Verified access token claims extracted after full JWT validation.
 */
public record JwtClaimsPayload(
        UUID userId,
        UUID organizationId,
        String tokenId,
        Instant issuedAt,
        Instant expiresAt,
        String tokenType
) {
}
