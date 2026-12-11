package com.shuklaji.apiaura.auth.dto.request;

import lombok.Getter;
import lombok.Setter;

/**
 * Optional request body for token refresh/logout when not relying on {@code HttpOnly} cookies.
 */
@Getter
@Setter
public class RefreshTokenRequest {

    private String refreshToken;
}
