package com.shuklaji.apiaura.common.security;

import lombok.Getter;
import org.springframework.security.core.AuthenticationException;

/**
 * Security exception thrown when a JWT fails structural, cryptographic, claim, or revocation validation.
 */
@Getter
public class JwtValidationException extends AuthenticationException {

    private final JwtAuthenticationErrorCode errorCode;

    public JwtValidationException(JwtAuthenticationErrorCode errorCode) {
        super(errorCode.getDefaultMessage());
        this.errorCode = errorCode;
    }

    public JwtValidationException(JwtAuthenticationErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public JwtValidationException(JwtAuthenticationErrorCode errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }
}
