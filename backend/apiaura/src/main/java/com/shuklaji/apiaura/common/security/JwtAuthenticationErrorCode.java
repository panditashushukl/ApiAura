package com.shuklaji.apiaura.common.security;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Standardized, non-leaky failure reasons for JWT authentication errors.
 */
@Getter
@RequiredArgsConstructor
public enum JwtAuthenticationErrorCode {

    MISSING_TOKEN("Authentication required", null),
    TOKEN_TOO_LARGE("Access token exceeds maximum allowed size", "invalid_request"),
    MALFORMED_TOKEN("Malformed access token", "invalid_token"),
    EXPIRED_TOKEN("Access token has expired", "invalid_token"),
    INVALID_SIGNATURE("Invalid access token signature", "invalid_token"),
    UNSUPPORTED_TOKEN("Unsupported access token", "invalid_token"),
    INVALID_CLAIMS("Invalid access token claims", "invalid_token"),
    INVALID_TOKEN_TYPE("Token type is not valid for API access", "invalid_token"),
    REVOKED_TOKEN("Access token has been revoked", "invalid_token"),
    USER_NOT_FOUND("Authenticated user account was not found", "invalid_token"),
    USER_INACTIVE("User account is not active", "invalid_token");

    private final String defaultMessage;
    private final String rfc6750ErrorCode;
}
