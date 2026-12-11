package com.shuklaji.apiaura.auth.service;

import com.shuklaji.apiaura.auth.dto.request.RefreshTokenRequest;
import com.shuklaji.apiaura.auth.dto.response.AuthResponse;
import com.shuklaji.apiaura.common.config.JwtProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Optional;

/**
 * Manages {@code HttpOnly}, {@code SameSite}, {@code Secure} access and refresh cookies
 * per ApiAura's cookie-driven authentication architecture.
 */
@Component
@RequiredArgsConstructor
public class AuthCookieManager {

    private final JwtProperties jwtProperties;

    public void setAuthCookies(HttpServletResponse response, AuthResponse authResponse) {
        ResponseCookie accessCookie = buildCookie(
                jwtProperties.getAccessTokenCookieName(),
                authResponse.getAccessToken(),
                Duration.ofMillis(jwtProperties.getAccessTokenExpiration())
        );

        ResponseCookie refreshCookie = buildCookie(
                jwtProperties.getRefreshTokenCookieName(),
                authResponse.getRefreshToken(),
                Duration.ofMillis(jwtProperties.getRefreshTokenExpiration())
        );

        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());
    }

    public void clearAuthCookies(HttpServletResponse response) {
        ResponseCookie accessCookie = buildCookie(
                jwtProperties.getAccessTokenCookieName(),
                "",
                Duration.ZERO
        );

        ResponseCookie refreshCookie = buildCookie(
                jwtProperties.getRefreshTokenCookieName(),
                "",
                Duration.ZERO
        );

        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie.toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.toString());
    }

    public Optional<String> resolveRefreshToken(RefreshTokenRequest requestBody, HttpServletRequest request) {
        if (requestBody != null && StringUtils.hasText(requestBody.getRefreshToken())) {
            return Optional.of(requestBody.getRefreshToken().trim());
        }
        return extractCookieValue(request, jwtProperties.getRefreshTokenCookieName());
    }

    public Optional<String> extractCookieValue(HttpServletRequest request, String cookieName) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null || !StringUtils.hasText(cookieName)) {
            return Optional.empty();
        }
        for (Cookie cookie : cookies) {
            if (cookie != null && cookieName.equals(cookie.getName()) && StringUtils.hasText(cookie.getValue())) {
                return Optional.of(cookie.getValue().trim());
            }
        }
        return Optional.empty();
    }

    private ResponseCookie buildCookie(String name, String value, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(jwtProperties.isCookieSecure())
                .path("/")
                .maxAge(maxAge)
                .sameSite(jwtProperties.getCookieSameSite())
                .build();
    }
}
