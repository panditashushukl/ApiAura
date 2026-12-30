package com.shuklaji.apiaura.ai.usage;

import com.shuklaji.apiaura.ai.provider.ModelDescriptor;
import com.shuklaji.apiaura.ai.provider.ModelRegistry;
import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.response.PageResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Platform-wide dual-provider LLM usage & provider health telemetry endpoints.
 * Restricted strictly to {@code SUPER_ADMIN} to prevent cross-tenant data leakage
 * to org-scoped {@code ADMIN} creators.
 */
@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
public class AiUsageDashboardController {

    private final AiUsageTrackingService usageTrackingService;
    private final ModelRegistry modelRegistry;

    @GetMapping("/usage/summary")
    public ApiResponse<AiUsageSummaryResponse> getUsageSummary(
            @RequestParam(defaultValue = "24") int windowHours
    ) {
        return ApiResponse.success(usageTrackingService.getSummary(windowHours));
    }

    @GetMapping("/usage/events")
    public ApiResponse<PageResponse<AiUsageEventResponse>> getUsageEvents(
            @RequestParam(required = false) String provider,
            @RequestParam(required = false) String modelId,
            @RequestParam(required = false) Boolean success,
            @RequestParam(required = false) Boolean fallbackUsed,
            @RequestParam(required = false) Boolean rateLimited,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        return ApiResponse.success(usageTrackingService.getEventsPaged(
                provider, modelId, success, fallbackUsed, rateLimited, page, size
        ));
    }

    @GetMapping("/providers/health")
    public ApiResponse<ProviderHealthResponse> getProviderHealth() {
        return ApiResponse.success(usageTrackingService.getProviderHealth());
    }

    @GetMapping("/models")
    public ApiResponse<List<ModelDescriptor>> listModels() {
        return ApiResponse.success(modelRegistry.allModels());
    }
}
