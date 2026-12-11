package com.shuklaji.apiaura.common.security;

import com.shuklaji.apiaura.common.config.JwtProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Extracts JWT access tokens from HTTP requests using industry-standard precedence:
 * <ol>
 *     <li>Explicit {@code Authorization: Bearer <token>} header (case-insensitive scheme per RFC 7235)</li>
 *     <li>Configured {@code HttpOnly} access token cookie (default {@code accessToken})</li>
 * </ol>
 */
@Component
@RequiredArgsConstructor
public class JwtTokenResolver {

    private static final String BEARER_SCHEME = "Bearer";
    private static final String BEARER_PREFIX = BEARER_SCHEME + " ";

    private final JwtProperties jwtProperties;

    /**
     * Resolves the raw JWT access token from the request, or {@code null} if no token was supplied.
     *
     * @throws JwtValidationException if an Authorization Bearer header or cookie value is explicitly malformed
     */
    public String resolveToken(HttpServletRequest request) {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(authHeader)) {
            String trimmedHeader = authHeader.trim();
            if (trimmedHeader.equalsIgnoreCase(BEARER_SCHEME)) {
                throw new JwtValidationException(
                        JwtAuthenticationErrorCode.MALFORMED_TOKEN,
                        "Bearer authorization header is missing a token"
                );
            }
            if (trimmedHeader.length() >= BEARER_PREFIX.length()
                    && trimmedHeader.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
                String token = trimmedHeader.substring(BEARER_PREFIX.length()).trim();
                if (!StringUtils.hasText(token)
                        || "null".equalsIgnoreCase(token)
                        || "undefined".equalsIgnoreCase(token)) {
                    throw new JwtValidationException(
                            JwtAuthenticationErrorCode.MALFORMED_TOKEN,
                            "Bearer authorization header is empty or malformed"
                    );
                }
                return token;
            }
        }

        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            String expectedCookieName = jwtProperties.getAccessTokenCookieName();
            for (Cookie cookie : cookies) {
                if (cookie != null
                        && expectedCookieName.equals(cookie.getName())
                        && StringUtils.hasText(cookie.getValue())) {
                    String token = cookie.getValue().trim();
                    if ("null".equalsIgnoreCase(token) || "undefined".equalsIgnoreCase(token)) {
                        throw new JwtValidationException(
                                JwtAuthenticationErrorCode.MALFORMED_TOKEN,
                                "Access token cookie is malformed"
                        );
                    }
                    return token;
                }
            }
        }

        return null;
    }
}
