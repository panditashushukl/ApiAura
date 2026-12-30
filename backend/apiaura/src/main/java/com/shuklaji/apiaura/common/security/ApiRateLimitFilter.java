package com.shuklaji.apiaura.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lightweight, lock-free fixed-window rate limiter protecting auth, AI, execution, and general REST endpoints.
 * Emits standard {@code X-RateLimit-Limit}, {@code X-RateLimit-Remaining}, and {@code Retry-After} headers.
 */
@Slf4j
@RequiredArgsConstructor
public class ApiRateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;

    private final RateLimitProperties properties;
    private final SecurityErrorResponseWriter errorResponseWriter;

    private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();
    private volatile long lastCleanupMs = System.currentTimeMillis();

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!properties.isEnabled()) {
            return true;
        }
        String method = request.getMethod();
        if ("OPTIONS".equalsIgnoreCase(method)) {
            return true;
        }
        String path = normalizedPath(request);
        return path.equals("/health") || path.startsWith("/actuator/health");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        long now = System.currentTimeMillis();
        maybeEvictExpired(now);

        String path = normalizedPath(request);
        BucketSpec spec = resolveSpec(path);
        String key = spec.tier() + ":" + resolveSubjectKey(request);

        Bucket bucket = buckets.compute(key, (k, existing) -> {
            if (existing == null || now - existing.windowStartMs >= WINDOW_MS) {
                return new Bucket(now, new AtomicInteger(0));
            }
            return existing;
        });

        int count = bucket.counter.incrementAndGet();
        int remaining = Math.max(0, spec.limit() - count);
        long resetSeconds = Math.max(1L, ((bucket.windowStartMs + WINDOW_MS) - now + 999L) / 1000L);

        response.setHeader("X-RateLimit-Limit", String.valueOf(spec.limit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(remaining));

        if (count > spec.limit()) {
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(resetSeconds));
            log.warn("Rate limit exceeded tier={} path={} limit={}", spec.tier(), path, spec.limit());
            errorResponseWriter.writeError(
                    request,
                    response,
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many requests. Please retry after " + resetSeconds + " seconds."
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private BucketSpec resolveSpec(String path) {
        if (path.startsWith("/auth/login")
                || path.startsWith("/auth/register")
                || path.startsWith("/auth/forgot-password")
                || path.startsWith("/auth/reset-password")) {
            return new BucketSpec("auth", properties.getAuthRequestsPerMinute());
        }
        if (path.startsWith("/ai/")) {
            return new BucketSpec("ai", properties.getAiRequestsPerMinute());
        }
        if (path.startsWith("/executions/")) {
            return new BucketSpec("exec", properties.getExecutionRequestsPerMinute());
        }
        return new BucketSpec("default", properties.getDefaultRequestsPerMinute());
    }

    private String resolveSubjectKey(HttpServletRequest request) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof UserPrincipal principal && principal.getUserId() != null) {
            return "u:" + principal.getUserId();
        }
        String xff = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(xff)) {
            return "ip:" + xff.split(",")[0].trim();
        }
        return "ip:" + (request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown");
    }

    private String normalizedPath(HttpServletRequest request) {
        String servletPath = request.getServletPath();
        if (StringUtils.hasText(servletPath)) {
            return servletPath;
        }
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        if (StringUtils.hasText(ctx) && uri.startsWith(ctx)) {
            return uri.substring(ctx.length());
        }
        return uri != null ? uri : "";
    }

    private void maybeEvictExpired(long now) {
        if (buckets.size() < properties.getMaxBuckets() && now - lastCleanupMs < WINDOW_MS) {
            return;
        }
        lastCleanupMs = now;
        Iterator<Map.Entry<String, Bucket>> it = buckets.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, Bucket> entry = it.next();
            if (now - entry.getValue().windowStartMs >= WINDOW_MS) {
                it.remove();
            }
        }
    }

    private record BucketSpec(String tier, int limit) {
    }

    private record Bucket(long windowStartMs, AtomicInteger counter) {
    }
}
