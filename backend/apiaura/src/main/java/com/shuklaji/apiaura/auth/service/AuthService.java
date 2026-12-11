package com.shuklaji.apiaura.auth.service;

import com.shuklaji.apiaura.auth.dto.request.ForgotPasswordRequest;
import com.shuklaji.apiaura.auth.dto.request.LoginRequest;
import com.shuklaji.apiaura.auth.dto.request.RegisterRequest;
import com.shuklaji.apiaura.auth.dto.request.ResetPasswordRequest;
import com.shuklaji.apiaura.auth.dto.response.AuthResponse;
import com.shuklaji.apiaura.user.entity.User;

import java.util.UUID;

/**
 * Modular service contract for authentication, token rotation, session revocation, and password recovery.
 */
public interface AuthService {

    AuthResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request);

    AuthResponse refresh(String rawRefreshToken);

    void logout(String rawRefreshToken, String rawAccessToken);

    void logoutAll(UUID userId, String rawRefreshToken);

    AuthResponse issueSession(User user);

    void forgotPassword(ForgotPasswordRequest request);

    void resetPassword(ResetPasswordRequest request);
}
