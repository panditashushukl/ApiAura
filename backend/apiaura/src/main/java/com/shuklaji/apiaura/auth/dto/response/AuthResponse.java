package com.shuklaji.apiaura.auth.dto.response;

import com.shuklaji.apiaura.user.dto.response.UserResponse;
import lombok.Builder;
import lombok.Getter;

/**
 * Authentication session payload returned on register, login, and refresh.
 * Browser clients authenticate via the companion {@code HttpOnly} cookies while
 * API clients may also consume the bearer token fields directly.
 */
@Getter
@Builder
public class AuthResponse {

    private String accessToken;
    private String refreshToken;
    private long expiresIn;
    private UserResponse user;
}
