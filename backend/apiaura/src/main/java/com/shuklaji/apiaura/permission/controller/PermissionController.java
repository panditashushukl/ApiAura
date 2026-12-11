package com.shuklaji.apiaura.permission.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.permission.dto.request.CreatePermissionRequest;
import com.shuklaji.apiaura.permission.dto.request.UpdatePermissionRequest;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.permission.service.PermissionService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST controller exposing the RBAC permission catalog.
 */
@RestController
@RequestMapping("/permissions")
@RequiredArgsConstructor
public class PermissionController {

    private static final String READ_GUARD =
            "hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('permission:read') or " +
            "hasAuthority('role:read') or hasAuthority('user:read') or hasAuthority('organization:read')";

    private final PermissionService permissionService;

    @GetMapping
    @PreAuthorize(READ_GUARD)
    public ApiResponse<List<PermissionResponse>> getAll(
            @RequestParam(required = false) String resource,
            @RequestParam(required = false) String search
    ) {
        return ApiResponse.success(permissionService.getAll(resource, search));
    }

    @GetMapping("/{permissionId}")
    @PreAuthorize(READ_GUARD)
    public ApiResponse<PermissionResponse> getById(@PathVariable UUID permissionId) {
        return ApiResponse.success(permissionService.getById(permissionId));
    }

    @GetMapping("/resource/{resource}")
    @PreAuthorize(READ_GUARD)
    public ApiResponse<List<PermissionResponse>> getByResource(@PathVariable String resource) {
        return ApiResponse.success(permissionService.getByResource(resource));
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasAuthority('permission:create')")
    public ResponseEntity<ApiResponse<PermissionResponse>> create(
            @Valid @RequestBody CreatePermissionRequest request
    ) {
        PermissionResponse created = permissionService.create(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Permission created", created));
    }

    @PatchMapping("/{permissionId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasAuthority('permission:update')")
    public ApiResponse<PermissionResponse> update(
            @PathVariable UUID permissionId,
            @Valid @RequestBody UpdatePermissionRequest request
    ) {
        return ApiResponse.success("Permission updated", permissionService.update(permissionId, request));
    }

    @DeleteMapping("/{permissionId}")
    @PreAuthorize("hasRole('SUPER_ADMIN') or hasAuthority('permission:delete')")
    public ApiResponse<Void> delete(@PathVariable UUID permissionId) {
        permissionService.delete(permissionId);
        return ApiResponse.success("Permission deleted");
    }
}
