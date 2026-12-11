package com.shuklaji.apiaura.common.config;

import io.jsonwebtoken.io.Decoders;
import jakarta.annotation.PostConstruct;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.nio.charset.StandardCharsets;

/**
 * Externalized configuration properties for JWT issuance, verification, and cookie transport.
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "security.jwt")
public class JwtProperties {

    private static final int MIN_HMAC_KEY_BYTES = 32;

    @NotBlank(message = "security.jwt.secret must be configured")
    private String secret;

    /**
     * Set to true when {@code security.jwt.secret} is Base64-encoded.
     */
    private boolean secretBase64Encoded = false;

    @Positive
    private long accessTokenExpiration = 900_000L;

    @Positive
    private long refreshTokenExpiration = 604_800_000L;

    @NotBlank
    private String issuer = "apiaura";

    @NotBlank
    private String audience = "apiaura-api";

    @PositiveOrZero
    private long clockSkewSeconds = 30L;

    @NotBlank
    private String accessTokenCookieName = "accessToken";

    @NotBlank
    private String refreshTokenCookieName = "refreshToken";

    private boolean cookieSecure = true;

    @NotBlank
    private String cookieSameSite = "Lax";

    @Min(512)
    private int maxTokenLength = 8192;

    @PostConstruct
    public void validateSecretStrength() {
        byte[] keyBytes = resolveSigningKeyBytes();
        if (keyBytes.length < MIN_HMAC_KEY_BYTES) {
            throw new IllegalStateException(
                    "security.jwt.secret must decode to at least " + MIN_HMAC_KEY_BYTES + " bytes (256 bits) for HS256"
            );
        }
    }

    /**
     * Resolves the raw HMAC key bytes from {@link #secret}.
     */
    public byte[] resolveSigningKeyBytes() {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("security.jwt.secret must not be blank");
        }
        return secretBase64Encoded
                ? Decoders.BASE64.decode(secret.trim())
                : secret.getBytes(StandardCharsets.UTF_8);
    }
}
