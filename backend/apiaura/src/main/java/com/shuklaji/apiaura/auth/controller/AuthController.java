package com.shuklaji.apiaura.auth.controller;

import com.shuklaji.apiaura.auth.dto.request.ForgotPasswordRequest;
import com.shuklaji.apiaura.auth.dto.request.LoginRequest;
import com.shuklaji.apiaura.auth.dto.request.RefreshTokenRequest;
import com.shuklaji.apiaura.auth.dto.request.RegisterRequest;
import com.shuklaji.apiaura.auth.dto.request.ResetPasswordRequest;
import com.shuklaji.apiaura.auth.dto.response.AuthResponse;
import com.shuklaji.apiaura.auth.service.AuthCookieManager;
import com.shuklaji.apiaura.auth.service.AuthService;
import com.shuklaji.apiaura.common.exception.UnauthorizedException;
import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.JwtTokenResolver;
import com.shuklaji.apiaura.common.security.JwtValidationException;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Authentication REST controller matching frontend {@code /api/v1/auth/*} endpoints.
 * Issues and rotates {@code HttpOnly} cookies for {@code accessToken} and {@code refreshToken}
 * while supporting automated silent session renewal via {@code /auth/refresh}.
 */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final AuthCookieManager authCookieManager;
    private final JwtTokenResolver jwtTokenResolver;

    @PostMapping("/register")
    public ApiResponse<AuthResponse> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletResponse response
    ) {
        AuthResponse authResponse = authService.register(request);
        authCookieManager.setAuthCookies(response, authResponse);
        return ApiResponse.success("Registration successful", authResponse);
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletResponse response
    ) {
        AuthResponse authResponse = authService.login(request);
        authCookieManager.setAuthCookies(response, authResponse);
        return ApiResponse.success("Login successful", authResponse);
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthResponse> refresh(
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse response
    ) {
        String refreshToken = authCookieManager.resolveRefreshToken(request, servletRequest)
                .orElseThrow(() -> {
                    authCookieManager.clearAuthCookies(response);
                    return new UnauthorizedException("Refresh token is required");
                });

        try {
            AuthResponse authResponse = authService.refresh(refreshToken);
            authCookieManager.setAuthCookies(response, authResponse);
            return ApiResponse.success("Token refreshed", authResponse);
        } catch (UnauthorizedException ex) {
            authCookieManager.clearAuthCookies(response);
            throw ex;
        }
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse response
    ) {
        String refreshToken = authCookieManager.resolveRefreshToken(request, servletRequest).orElse(null);
        String accessToken = resolveOptionalAccessToken(servletRequest);

        authService.logout(refreshToken, accessToken);
        authCookieManager.clearAuthCookies(response);

        return ApiResponse.success("Logout successful");
    }

    @PostMapping("/logout-all")
    public ApiResponse<Void> logoutAll(
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse response
    ) {
        UUID currentUserId = SecurityUtils.getAuthentication()
                .map(auth -> SecurityUtils.getCurrentUserId())
                .orElse(null);
        String refreshToken = authCookieManager.resolveRefreshToken(request, servletRequest).orElse(null);

        authService.logoutAll(currentUserId, refreshToken);
        authCookieManager.clearAuthCookies(response);

        return ApiResponse.success("Logged out from all devices");
    }

    @PostMapping("/forgot-password")
    public ApiResponse<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.forgotPassword(request);
        return ApiResponse.success(
                "If an account with this email exists, a password reset link has been dispatched."
        );
    }

    @PostMapping("/reset-password")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(request);
        return ApiResponse.success("Password reset successfully. You can now log in with your new password.");
    }

    private String resolveOptionalAccessToken(HttpServletRequest request) {
        try {
            return jwtTokenResolver.resolveToken(request);
        } catch (JwtValidationException ex) {
            return null;
        }
    }
}
