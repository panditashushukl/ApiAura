package com.shuklaji.apiaura.common.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;

/**
 * Handles authorization failures (HTTP 403) inside the security filter chain
 * with standardized JSON {@link com.shuklaji.apiaura.common.response.ErrorResponse} bodies.
 */
@Component
@RequiredArgsConstructor
public class RestAccessDeniedHandler implements AccessDeniedHandler {

    private static final String DEFAULT_MESSAGE =
            "Access denied: you do not have permission to perform this action";

    private final SecurityErrorResponseWriter responseWriter;

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException
    ) throws IOException {
        String message = (accessDeniedException instanceof OrganizationAccessDeniedException
                && StringUtils.hasText(accessDeniedException.getMessage()))
                ? accessDeniedException.getMessage()
                : DEFAULT_MESSAGE;

        responseWriter.writeError(request, response, HttpStatus.FORBIDDEN, message);
    }
}
