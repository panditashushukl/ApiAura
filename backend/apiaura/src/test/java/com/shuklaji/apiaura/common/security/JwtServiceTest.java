package com.shuklaji.apiaura.common.security;

import com.shuklaji.apiaura.common.config.JwtProperties;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Date;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String TEST_SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef";

    private JwtProperties createProperties() {
        JwtProperties props = new JwtProperties();
        props.setSecret(TEST_SECRET);
        props.setAccessTokenExpiration(900_000L);
        props.setRefreshTokenExpiration(604_800_000L);
        props.setIssuer("apiaura");
        props.setAudience("apiaura-api");
        props.setClockSkewSeconds(30L);
        props.setMaxTokenLength(8192);
        props.validateSecretStrength();
        return props;
    }

    @Test
    void shouldRejectWeakSecretAtStartupValidation() {
        JwtProperties props = new JwtProperties();
        props.setSecret("short-secret");

        assertThatThrownBy(props::validateSecretStrength)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 bytes");
    }

    @Test
    void shouldSupportBase64EncodedSecret() {
        byte[] raw = new byte[32];
        for (int i = 0; i < raw.length; i++) {
            raw[i] = (byte) (i + 1);
        }
        JwtProperties props = new JwtProperties();
        props.setSecretBase64Encoded(true);
        props.setSecret(Base64.getEncoder().encodeToString(raw));
        props.validateSecretStrength();

        JwtService jwtService = new JwtService(props, new InMemoryTokenRevocationStore());
        UUID userId = UUID.randomUUID();
        String token = jwtService.generateAccessToken(userId);

        assertThat(jwtService.extractUserId(token)).isEqualTo(userId);
    }

    @Test
    void shouldGenerateAndValidateStandardAccessTokenClaims() {
        Instant fixedNow = Instant.parse("2026-12-11T10:00:00Z");
        Clock clock = Clock.fixed(fixedNow, ZoneOffset.UTC);
        JwtService jwtService = new JwtService(createProperties(), new InMemoryTokenRevocationStore(clock), clock);

        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        String token = jwtService.generateAccessToken(
                userId,
                orgId,
                Map.of(
                        "sub", UUID.randomUUID().toString(),
                        "iss", "spoofed-issuer",
                        "aud", "spoofed-audience",
                        "type", "refresh",
                        "role", "ADMIN"
                )
        );

        JwtClaimsPayload payload = jwtService.parseAndValidateAccessToken(token);
        assertThat(payload.userId()).isEqualTo(userId);
        assertThat(payload.organizationId()).isEqualTo(orgId);
        assertThat(payload.tokenId()).isNotBlank();
        assertThat(payload.tokenType()).isEqualTo(JwtService.TOKEN_TYPE_ACCESS);
        assertThat(payload.issuedAt()).isEqualTo(fixedNow);
        assertThat(payload.expiresAt()).isEqualTo(fixedNow.plusMillis(900_000L));
    }

    @Test
    void shouldRejectPrematureNotBeforeToken() {
        SecretKey key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        JwtService verifier = new JwtService(createProperties(), new InMemoryTokenRevocationStore());

        String prematureToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(UUID.randomUUID().toString())
                .issuer("apiaura")
                .audience().add("apiaura-api").and()
                .issuedAt(Date.from(now))
                .notBefore(Date.from(now.plusSeconds(120)))
                .expiration(Date.from(now.plusSeconds(600)))
                .claim("type", "access")
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> verifier.parseAndValidateAccessToken(prematureToken))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.INVALID_CLAIMS);
    }

    @Test
    void shouldRespectClockSkewAndRejectExpiredTokenPastSkew() {
        Instant issuedAt = Instant.parse("2026-12-11T10:00:00Z");
        Clock issueClock = Clock.fixed(issuedAt, ZoneOffset.UTC);
        JwtProperties props = createProperties();
        props.setAccessTokenExpiration(60_000L);
        props.setClockSkewSeconds(30L);

        InMemoryTokenRevocationStore revocationStore = new InMemoryTokenRevocationStore(issueClock);
        JwtService issuingService = new JwtService(props, revocationStore, issueClock);
        String token = issuingService.generateAccessToken(UUID.randomUUID());

        // 20 seconds past expiration (within 30s skew) -> still valid
        Clock withinSkewClock = Clock.fixed(issuedAt.plusSeconds(80), ZoneOffset.UTC);
        JwtService withinSkewService = new JwtService(props, revocationStore, withinSkewClock);
        assertThat(withinSkewService.isValid(token)).isTrue();

        // 35 seconds past expiration (outside 30s skew) -> rejected as EXPIRED_TOKEN
        Clock pastSkewClock = Clock.fixed(issuedAt.plusSeconds(95), ZoneOffset.UTC);
        JwtService pastSkewService = new JwtService(props, revocationStore, pastSkewClock);
        assertThatThrownBy(() -> pastSkewService.parseAndValidateAccessToken(token))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.EXPIRED_TOKEN);
    }

    @Test
    void shouldRejectUnsignedAlgNoneToken() {
        JwtService jwtService = new JwtService(createProperties(), new InMemoryTokenRevocationStore());
        String header = Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(("{\"sub\":\"" + UUID.randomUUID() + "\",\"type\":\"access\"}")
                        .getBytes(StandardCharsets.UTF_8));
        String unsignedToken = header + "." + payload + ".";

        assertThatThrownBy(() -> jwtService.parseAndValidateAccessToken(unsignedToken))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isIn(JwtAuthenticationErrorCode.UNSUPPORTED_TOKEN, JwtAuthenticationErrorCode.MALFORMED_TOKEN);
    }

    @Test
    void shouldRejectTokenWithInvalidSignature() {
        JwtProperties otherProps = createProperties();
        otherProps.setSecret("different-strong-secret-key-with-more-than-32-bytes!");
        JwtService otherIssuer = new JwtService(otherProps, new InMemoryTokenRevocationStore());
        String foreignToken = otherIssuer.generateAccessToken(UUID.randomUUID());

        JwtService verifier = new JwtService(createProperties(), new InMemoryTokenRevocationStore());
        assertThatThrownBy(() -> verifier.parseAndValidateAccessToken(foreignToken))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.INVALID_SIGNATURE);
    }

    @Test
    void shouldRejectTokenWithWrongIssuerAudienceOrType() {
        SecretKey key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        JwtService verifier = new JwtService(createProperties(), new InMemoryTokenRevocationStore());

        String wrongIssuerToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(UUID.randomUUID().toString())
                .issuer("evil-issuer")
                .audience().add("apiaura-api").and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .claim("type", "access")
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> verifier.parseAndValidateAccessToken(wrongIssuerToken))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.INVALID_CLAIMS);

        String refreshTypeToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(UUID.randomUUID().toString())
                .issuer("apiaura")
                .audience().add("apiaura-api").and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(300)))
                .claim("type", "refresh")
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        assertThatThrownBy(() -> verifier.parseAndValidateAccessToken(refreshTypeToken))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.INVALID_TOKEN_TYPE);
    }

    @Test
    void shouldRejectRevokedJtiAndUserWideRevocation() {
        Instant t0 = Instant.parse("2026-12-11T10:00:00Z");
        InMemoryTokenRevocationStore store = new InMemoryTokenRevocationStore(Clock.fixed(t0, ZoneOffset.UTC));
        JwtProperties props = createProperties();
        JwtService jwtService = new JwtService(props, store, Clock.fixed(t0, ZoneOffset.UTC));

        UUID userId = UUID.randomUUID();
        String token1 = jwtService.generateAccessToken(userId);
        JwtClaimsPayload claims1 = jwtService.parseAndValidateAccessToken(token1);

        // Revoke single jti
        store.revokeToken(claims1.tokenId(), claims1.expiresAt());
        assertThatThrownBy(() -> jwtService.parseAndValidateAccessToken(token1))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.REVOKED_TOKEN);

        // Issue token2 at t0+5s, revoke all at t0+10s, issue token3 at t0+15s
        Instant t1 = t0.plusSeconds(5);
        JwtService serviceAtT1 = new JwtService(props, store, Clock.fixed(t1, ZoneOffset.UTC));
        String token2 = serviceAtT1.generateAccessToken(userId);

        store.revokeAllUserTokens(userId, t0.plusSeconds(10));

        Instant t3 = t0.plusSeconds(15);
        JwtService serviceAtT3 = new JwtService(props, store, Clock.fixed(t3, ZoneOffset.UTC));
        String token3 = serviceAtT3.generateAccessToken(userId);

        assertThatThrownBy(() -> serviceAtT3.parseAndValidateAccessToken(token2))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.REVOKED_TOKEN);
        assertThat(serviceAtT3.isValid(token3)).isTrue();
    }

    @Test
    void shouldRejectOversizedToken() {
        JwtProperties props = createProperties();
        props.setMaxTokenLength(512);
        JwtService jwtService = new JwtService(props, new InMemoryTokenRevocationStore());
        String oversized = "a".repeat(600);

        assertThatThrownBy(() -> jwtService.parseAndValidateAccessToken(oversized))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.TOKEN_TOO_LARGE);
    }
}
