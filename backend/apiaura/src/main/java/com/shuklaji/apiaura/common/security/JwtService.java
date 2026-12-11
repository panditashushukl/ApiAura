package com.shuklaji.apiaura.common.security;

import com.shuklaji.apiaura.common.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.PrematureJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SecurityException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Industry-standard JWT issuance and validation service enforcing HS256 signatures,
 * standard claims ({@code iss}, {@code aud}, {@code sub}, {@code jti}, {@code iat}, {@code nbf}, {@code exp}),
 * token type separation ({@code type=access}), clock skew tolerance, and revocation checks.
 */
@Service
public class JwtService {

    public static final String CLAIM_TOKEN_TYPE = "type";
    public static final String CLAIM_ORG_ID = "orgId";
    public static final String TOKEN_TYPE_ACCESS = "access";

    private static final Set<String> RESERVED_CLAIMS = Set.of(
            Claims.ID,
            Claims.SUBJECT,
            Claims.ISSUER,
            Claims.AUDIENCE,
            Claims.ISSUED_AT,
            Claims.NOT_BEFORE,
            Claims.EXPIRATION,
            CLAIM_TOKEN_TYPE,
            CLAIM_ORG_ID
    );

    private final JwtProperties properties;
    private final TokenRevocationValidator tokenRevocationValidator;
    private final Clock clock;
    private final SecretKey signingKey;
    private final JwtParser jwtParser;

    @Autowired
    public JwtService(JwtProperties properties, TokenRevocationValidator tokenRevocationValidator) {
        this(properties, tokenRevocationValidator, Clock.systemUTC());
    }

    public JwtService(
            JwtProperties properties,
            TokenRevocationValidator tokenRevocationValidator,
            Clock clock
    ) {
        this.properties = Objects.requireNonNull(properties, "JwtProperties must not be null");
        this.tokenRevocationValidator = Objects.requireNonNull(
                tokenRevocationValidator,
                "TokenRevocationValidator must not be null"
        );
        this.clock = Objects.requireNonNull(clock, "Clock must not be null");
        properties.validateSecretStrength();
        this.signingKey = Keys.hmacShaKeyFor(properties.resolveSigningKeyBytes());
        this.jwtParser = buildParser(this.signingKey, properties, this.clock);
    }

    public String generateAccessToken(UUID userId) {
        return generateAccessToken(userId, null, Map.of());
    }

    public String generateAccessToken(UUID userId, UUID organizationId) {
        return generateAccessToken(userId, organizationId, Map.of());
    }

    public String generateAccessToken(UUID userId, UUID organizationId, Map<String, Object> extraClaims) {
        Objects.requireNonNull(userId, "userId must not be null");

        Instant now = clock.instant();
        Instant expiry = now.plusMillis(properties.getAccessTokenExpiration());

        JwtBuilder builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(userId.toString())
                .issuer(properties.getIssuer())
                .audience().add(properties.getAudience()).and()
                .issuedAt(Date.from(now))
                .notBefore(Date.from(now))
                .expiration(Date.from(expiry));

        if (extraClaims != null && !extraClaims.isEmpty()) {
            extraClaims.forEach((key, value) -> {
                if (StringUtils.hasText(key) && !RESERVED_CLAIMS.contains(key)) {
                    builder.claim(key, value);
                }
            });
        }

        if (organizationId != null) {
            builder.claim(CLAIM_ORG_ID, organizationId.toString());
        }

        return builder
                .claim(CLAIM_TOKEN_TYPE, TOKEN_TYPE_ACCESS)
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * Parses, cryptographically verifies, and validates an access token.
     *
     * @throws JwtValidationException if the token is missing, malformed, expired, wrong type, or revoked
     */
    public JwtClaimsPayload parseAndValidateAccessToken(String token) {
        if (!StringUtils.hasText(token)) {
            throw new JwtValidationException(JwtAuthenticationErrorCode.MISSING_TOKEN);
        }
        if (token.length() > properties.getMaxTokenLength()) {
            throw new JwtValidationException(JwtAuthenticationErrorCode.TOKEN_TOO_LARGE);
        }

        Claims claims = parseSignedClaims(token);
        return validateClaims(claims);
    }

    public boolean isValid(String token) {
        try {
            parseAndValidateAccessToken(token);
            return true;
        } catch (JwtValidationException ex) {
            return false;
        }
    }

    public UUID extractUserId(String token) {
        return parseAndValidateAccessToken(token).userId();
    }

    private Claims parseSignedClaims(String token) {
        try {
            return jwtParser.parseSignedClaims(token).getPayload();
        } catch (ExpiredJwtException ex) {
            throw new JwtValidationException(
                    JwtAuthenticationErrorCode.EXPIRED_TOKEN,
                    JwtAuthenticationErrorCode.EXPIRED_TOKEN.getDefaultMessage(),
                    ex
            );
        } catch (PrematureJwtException ex) {
            throw new JwtValidationException(
                    JwtAuthenticationErrorCode.INVALID_CLAIMS,
                    "Access token is not yet active",
                    ex
            );
        } catch (UnsupportedJwtException ex) {
            throw new JwtValidationException(
                    JwtAuthenticationErrorCode.UNSUPPORTED_TOKEN,
                    JwtAuthenticationErrorCode.UNSUPPORTED_TOKEN.getDefaultMessage(),
                    ex
            );
        } catch (MalformedJwtException ex) {
            throw new JwtValidationException(
                    JwtAuthenticationErrorCode.MALFORMED_TOKEN,
                    JwtAuthenticationErrorCode.MALFORMED_TOKEN.getDefaultMessage(),
                    ex
            );
        } catch (SecurityException ex) {
            throw new JwtValidationException(
                    JwtAuthenticationErrorCode.INVALID_SIGNATURE,
                    JwtAuthenticationErrorCode.INVALID_SIGNATURE.getDefaultMessage(),
                    ex
            );
        } catch (JwtException | IllegalArgumentException ex) {
            throw new JwtValidationException(
                    JwtAuthenticationErrorCode.INVALID_CLAIMS,
                    JwtAuthenticationErrorCode.INVALID_CLAIMS.getDefaultMessage(),
                    ex
            );
        }
    }

    private JwtClaimsPayload validateClaims(Claims claims) {
        String tokenType = claims.get(CLAIM_TOKEN_TYPE, String.class);
        if (!TOKEN_TYPE_ACCESS.equals(tokenType)) {
            throw new JwtValidationException(JwtAuthenticationErrorCode.INVALID_TOKEN_TYPE);
        }

        String tokenId = claims.getId();
        if (!StringUtils.hasText(tokenId)) {
            throw new JwtValidationException(
                    JwtAuthenticationErrorCode.INVALID_CLAIMS,
                    "Access token is missing required jti claim"
            );
        }

        Date issuedAtDate = claims.getIssuedAt();
        Date expiresAtDate = claims.getExpiration();
        if (issuedAtDate == null || expiresAtDate == null) {
            throw new JwtValidationException(
                    JwtAuthenticationErrorCode.INVALID_CLAIMS,
                    "Access token is missing required timestamp claims"
            );
        }

        UUID userId = parseUuidClaim(claims.getSubject(), "sub");
        UUID organizationId = parseOptionalUuidClaim(claims.get(CLAIM_ORG_ID, String.class), CLAIM_ORG_ID);
        Instant issuedAt = issuedAtDate.toInstant();
        Instant expiresAt = expiresAtDate.toInstant();

        if (tokenRevocationValidator.isRevoked(tokenId, userId, issuedAt)) {
            throw new JwtValidationException(JwtAuthenticationErrorCode.REVOKED_TOKEN);
        }

        return new JwtClaimsPayload(userId, organizationId, tokenId, issuedAt, expiresAt, tokenType);
    }

    private UUID parseUuidClaim(String rawValue, String claimName) {
        if (!StringUtils.hasText(rawValue)) {
            throw new JwtValidationException(
                    JwtAuthenticationErrorCode.INVALID_CLAIMS,
                    "Access token is missing required " + claimName + " claim"
            );
        }
        try {
            return UUID.fromString(rawValue.trim());
        } catch (IllegalArgumentException ex) {
            throw new JwtValidationException(
                    JwtAuthenticationErrorCode.INVALID_CLAIMS,
                    "Access token contains invalid " + claimName + " UUID claim",
                    ex
            );
        }
    }

    private UUID parseOptionalUuidClaim(String rawValue, String claimName) {
        if (!StringUtils.hasText(rawValue)) {
            return null;
        }
        return parseUuidClaim(rawValue, claimName);
    }

    private static JwtParser buildParser(SecretKey signingKey, JwtProperties properties, Clock clock) {
        var parserBuilder = Jwts.parser()
                .verifyWith(signingKey)
                .clock(() -> Date.from(clock.instant()))
                .clockSkewSeconds(properties.getClockSkewSeconds());

        if (StringUtils.hasText(properties.getIssuer())) {
            parserBuilder.requireIssuer(properties.getIssuer());
        }
        if (StringUtils.hasText(properties.getAudience())) {
            parserBuilder.requireAudience(properties.getAudience());
        }

        return parserBuilder.build();
    }
}
