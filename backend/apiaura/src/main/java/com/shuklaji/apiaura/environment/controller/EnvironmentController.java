package com.shuklaji.apiaura.environment.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.environment.dto.request.CreateEnvironmentRequest;
import com.shuklaji.apiaura.environment.dto.request.UpdateEnvironmentRequest;
import com.shuklaji.apiaura.environment.dto.response.EnvironmentResponse;
import com.shuklaji.apiaura.environment.service.EnvironmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/environments")
@RequiredArgsConstructor
public class EnvironmentController {

    private final EnvironmentService environmentService;

    @GetMapping("/project/{projectId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<EnvironmentResponse>> getByProject(@PathVariable UUID projectId) {
        return ApiResponse.success(environmentService.getByProject(projectId, SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/{environmentId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<EnvironmentResponse> getById(@PathVariable UUID environmentId) {
        return ApiResponse.success(environmentService.getById(environmentId, SecurityUtils.getCurrentUserId()));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<EnvironmentResponse>> create(
            @Valid @RequestBody CreateEnvironmentRequest request
    ) {
        EnvironmentResponse created = environmentService.create(SecurityUtils.getCurrentUserId(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Environment created", created));
    }

    @PatchMapping("/{environmentId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<EnvironmentResponse> update(
            @PathVariable UUID environmentId,
            @Valid @RequestBody UpdateEnvironmentRequest request
    ) {
        return ApiResponse.success(
                "Environment updated",
                environmentService.update(environmentId, SecurityUtils.getCurrentUserId(), request)
        );
    }

    @DeleteMapping("/{environmentId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> delete(@PathVariable UUID environmentId) {
        environmentService.delete(environmentId, SecurityUtils.getCurrentUserId());
        return ApiResponse.success("Environment deleted");
    }
}
