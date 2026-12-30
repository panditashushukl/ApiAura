package com.shuklaji.apiaura.common.exception;

import com.shuklaji.apiaura.common.response.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.authentication.BadCredentialsException;


import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(
            ApiException exception,
            HttpServletRequest request
    ) {
        log.warn("API Exception occurred: status={}, path={}, message={}",
                exception.getStatus(), request.getRequestURI(), exception.getMessage());

        ErrorResponse response = ErrorResponse.builder()
                .success(false)
                .message(exception.getMessage())
                .error(exception.getStatus().getReasonPhrase())
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .traceId(MDC.get("traceId"))
                .build();

        return ResponseEntity
                .status(exception.getStatus())
                .body(response);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidationException(
            MethodArgumentNotValidException exception,
            HttpServletRequest request
    ) {
        Map<String, String> errors = new HashMap<>();

        exception.getBindingResult()
                .getFieldErrors()
                .forEach(error ->
                        errors.put(
                                error.getField(),
                                error.getDefaultMessage()
                        )
                );

        log.warn("Validation failed for request path={}: errors={}", request.getRequestURI(), errors);

        ErrorResponse response = ErrorResponse.builder()
                .success(false)
                .message("Validation failed")
                .error(HttpStatus.BAD_REQUEST.getReasonPhrase())
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .traceId(MDC.get("traceId"))
                .validationErrors(errors)
                .build();

        return ResponseEntity
                .badRequest()
                .body(response);
    }

    @ExceptionHandler({AuthenticationException.class, BadCredentialsException.class})
    public ResponseEntity<ErrorResponse> handleAuthenticationException(
            AuthenticationException exception,
            HttpServletRequest request
    ) {
        log.warn("Authentication failed for path={}: {}", request.getRequestURI(), exception.getMessage());

        ErrorResponse response = ErrorResponse.builder()
                .success(false)
                .message("Invalid email or password. Please enter valid credentials.")
                .error(HttpStatus.UNAUTHORIZED.getReasonPhrase())
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .traceId(MDC.get("traceId"))
                .build();

        return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .body(response);
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<Object> handleAccessDeniedException(
            org.springframework.security.access.AccessDeniedException exception,
            HttpServletRequest request,
            jakarta.servlet.http.HttpServletResponse response
    ) {
        log.warn("Access denied for path={}: {}", request.getRequestURI(), exception.getMessage());

        if (response != null && response.isCommitted()) {
            return null;
        }
        String message = "Access denied: you do not have permission to perform this action";
        if (isEventStreamContext(request, response)) {
            return buildSseErrorResponse(HttpStatus.FORBIDDEN, message);
        }

        ErrorResponse body = ErrorResponse.builder()
                .success(false)
                .message(message)
                .error(HttpStatus.FORBIDDEN.getReasonPhrase())
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .traceId(MDC.get("traceId"))
                .build();

        return ResponseEntity
                .status(HttpStatus.FORBIDDEN)
                .body(body);
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResourceFound(
            org.springframework.web.servlet.resource.NoResourceFoundException exception,
            HttpServletRequest request
    ) {
        ErrorResponse response = ErrorResponse.builder()
                .success(false)
                .message("Resource not found")
                .error(HttpStatus.NOT_FOUND.getReasonPhrase())
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .traceId(MDC.get("traceId"))
                .build();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleHttpMessageNotReadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                "status", HttpStatus.BAD_REQUEST.value(),
                "error", "Bad Request",
                "message", "Required request body is missing or unreadable"
        ));
    }

    @ExceptionHandler(org.springframework.web.context.request.async.AsyncRequestNotUsableException.class)
    public ResponseEntity<Object> handleAsyncRequestNotUsable(
            org.springframework.web.context.request.async.AsyncRequestNotUsableException exception,
            HttpServletRequest request
    ) {
        log.debug("Async connection closed before completion for path={}: {}",
                request.getRequestURI(), exception.getMessage());
        return null;
    }

    @ExceptionHandler(org.springframework.web.context.request.async.AsyncRequestTimeoutException.class)
    public ResponseEntity<Object> handleAsyncRequestTimeout(
            org.springframework.web.context.request.async.AsyncRequestTimeoutException exception,
            HttpServletRequest request,
            jakarta.servlet.http.HttpServletResponse response
    ) {
        log.debug("Async request timed out for path={}", request.getRequestURI());
        if ((response != null && response.isCommitted()) || isEventStreamContext(request, response)) {
            return null;
        }
        ErrorResponse body = ErrorResponse.builder()
                .success(false)
                .message("Request timed out")
                .error(HttpStatus.SERVICE_UNAVAILABLE.getReasonPhrase())
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .traceId(MDC.get("traceId"))
                .build();
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleGenericException(
            Exception exception,
            HttpServletRequest request,
            jakarta.servlet.http.HttpServletResponse response
    ) {
        log.error("Unhandled exception occurred: path={}, message={}",
                request.getRequestURI(), exception.getMessage(), exception);

        if (response != null && response.isCommitted()) {
            return null;
        }
        if (isEventStreamContext(request, response)) {
            return buildSseErrorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
        }

        ErrorResponse body = ErrorResponse.builder()
                .success(false)
                .message("An unexpected error occurred")
                .error(HttpStatus.INTERNAL_SERVER_ERROR.getReasonPhrase())
                .path(request.getRequestURI())
                .timestamp(Instant.now())
                .traceId(MDC.get("traceId"))
                .build();

        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(body);
    }

    private boolean isEventStreamContext(
            HttpServletRequest request,
            jakarta.servlet.http.HttpServletResponse response
    ) {
        String contentType = response != null ? response.getContentType() : null;
        if (contentType != null && contentType.contains(org.springframework.http.MediaType.TEXT_EVENT_STREAM_VALUE)) {
            return true;
        }
        Object producible = request.getAttribute(org.springframework.web.servlet.HandlerMapping.PRODUCIBLE_MEDIA_TYPES_ATTRIBUTE);
        if (producible instanceof java.util.Collection<?> mediaTypes && !mediaTypes.isEmpty()) {
            boolean hasSse = mediaTypes.stream()
                    .map(Object::toString)
                    .anyMatch(mt -> mt.contains(org.springframework.http.MediaType.TEXT_EVENT_STREAM_VALUE));
            boolean hasJson = mediaTypes.stream()
                    .map(Object::toString)
                    .anyMatch(mt -> mt.contains(org.springframework.http.MediaType.APPLICATION_JSON_VALUE));
            if (hasSse && !hasJson) {
                return true;
            }
        }
        String accept = request.getHeader("Accept");
        return accept != null
                && accept.contains(org.springframework.http.MediaType.TEXT_EVENT_STREAM_VALUE)
                && !accept.contains(org.springframework.http.MediaType.APPLICATION_JSON_VALUE)
                && !accept.contains("*/*");
    }

    private ResponseEntity<Object> buildSseErrorResponse(HttpStatus status, String message) {
        String escaped = message != null
                ? message.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ")
                : "An unexpected error occurred";
        String payload = "event: error\ndata: {\"type\":\"ERROR\",\"error\":\"" + escaped + "\"}\n\n";
        return ResponseEntity.status(status)
                .contentType(org.springframework.http.MediaType.TEXT_EVENT_STREAM)
                .body(payload);
    }
}
