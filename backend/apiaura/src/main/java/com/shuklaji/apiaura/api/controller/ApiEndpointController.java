package com.shuklaji.apiaura.api.controller;

import com.shuklaji.apiaura.api.dto.request.CreateApiEndpointRequest;
import com.shuklaji.apiaura.api.dto.request.UpdateApiEndpointRequest;
import com.shuklaji.apiaura.api.dto.response.ApiEndpointResponse;
import com.shuklaji.apiaura.api.service.ApiEndpointService;
import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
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
@RequestMapping("/apis")
@RequiredArgsConstructor
public class ApiEndpointController {

    private final ApiEndpointService apiEndpointService;

    @GetMapping("/folder/{folderId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ApiEndpointResponse>> getByFolder(@PathVariable UUID folderId) {
        return ApiResponse.success(apiEndpointService.getByFolder(folderId, SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/project/{projectId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ApiEndpointResponse>> getByProject(@PathVariable UUID projectId) {
        return ApiResponse.success(apiEndpointService.getByProject(projectId, SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/{apiId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ApiEndpointResponse> getById(@PathVariable UUID apiId) {
        return ApiResponse.success(apiEndpointService.getById(apiId, SecurityUtils.getCurrentUserId()));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<ApiEndpointResponse>> create(
            @Valid @RequestBody CreateApiEndpointRequest request
    ) {
        ApiEndpointResponse created = apiEndpointService.create(SecurityUtils.getCurrentUserId(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("API created", created));
    }

    @PatchMapping("/{apiId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ApiEndpointResponse> update(
            @PathVariable UUID apiId,
            @Valid @RequestBody UpdateApiEndpointRequest request
    ) {
        return ApiResponse.success(
                "API updated",
                apiEndpointService.update(apiId, SecurityUtils.getCurrentUserId(), request)
        );
    }

    @DeleteMapping("/{apiId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> delete(@PathVariable UUID apiId) {
        apiEndpointService.delete(apiId, SecurityUtils.getCurrentUserId());
        return ApiResponse.success("API deleted");
    }
}
