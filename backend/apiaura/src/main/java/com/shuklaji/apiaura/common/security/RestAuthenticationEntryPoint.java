package com.shuklaji.apiaura.common.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;

/**
 * Handles unauthenticated requests with RFC 6750 {@code WWW-Authenticate} headers
 * and standardized JSON {@link com.shuklaji.apiaura.common.response.ErrorResponse} bodies.
 */
@Component
@RequiredArgsConstructor
public class RestAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final String REALM = "apiaura";

    private final SecurityErrorResponseWriter responseWriter;

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException
    ) throws IOException {
        JwtValidationException jwtEx = resolveJwtException(request, authException);

        String message = jwtEx != null
                ? jwtEx.getMessage()
                : JwtAuthenticationErrorCode.MISSING_TOKEN.getDefaultMessage();

        response.setHeader(HttpHeaders.WWW_AUTHENTICATE, buildWwwAuthenticateHeader(jwtEx));
        responseWriter.writeError(request, response, HttpStatus.UNAUTHORIZED, message);
    }

    private JwtValidationException resolveJwtException(
            HttpServletRequest request,
            AuthenticationException authException
    ) {
        if (authException instanceof JwtValidationException jwtEx) {
            return jwtEx;
        }
        Object attr = request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE);
        if (attr instanceof JwtValidationException jwtEx) {
            return jwtEx;
        }
        return null;
    }

    private String buildWwwAuthenticateHeader(JwtValidationException jwtEx) {
        if (jwtEx == null || jwtEx.getErrorCode().getRfc6750ErrorCode() == null) {
            return "Bearer realm=\"" + REALM + "\"";
        }
        String description = sanitizeHeaderValue(jwtEx.getMessage());
        return "Bearer realm=\"" + REALM + "\", error=\""
                + jwtEx.getErrorCode().getRfc6750ErrorCode()
                + "\", error_description=\"" + description + "\"";
    }

    private String sanitizeHeaderValue(String value) {
        if (!StringUtils.hasText(value)) {
            return "Authentication failed";
        }
        return value.replaceAll("[\\r\\n\"]", "");
    }
}
