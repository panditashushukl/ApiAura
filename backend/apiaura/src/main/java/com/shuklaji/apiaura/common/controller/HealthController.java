package com.shuklaji.apiaura.common.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

/**
 * Lightweight public liveness endpoint matching {@code /api/v1/health} allowlist.
 */
@RestController
@RequestMapping("/health")
public class HealthController {

    @GetMapping
    public ApiResponse<Map<String, Object>> health() {
        return ApiResponse.success(Map.of(
                "status", "UP",
                "service", "ApiAura",
                "timestamp", Instant.now().toString()
        ));
    }
}
