package com.shuklaji.apiaura.common.security;

import com.shuklaji.apiaura.common.response.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

/**
 * Serializes uniform {@link ErrorResponse} JSON payloads for security filter-chain errors,
 * matching {@link com.shuklaji.apiaura.common.exception.GlobalExceptionHandler}.
 */
@Component
@RequiredArgsConstructor
public class SecurityErrorResponseWriter {

    private static final String MDC_TRACE_ID = "traceId";

    private final ObjectMapper objectMapper;

    public void writeError(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String message
    ) throws IOException {
        if (response.isCommitted()) {
            return;
        }

        ErrorResponse errorResponse = ErrorResponse.builder()
                .success(false)
                .message(message)
                .error(status.getReasonPhrase())
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .traceId(MDC.get(MDC_TRACE_ID))
                .build();

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), errorResponse);
    }
}
