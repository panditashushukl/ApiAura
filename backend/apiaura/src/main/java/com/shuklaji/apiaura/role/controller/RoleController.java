package com.shuklaji.apiaura.role.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.role.dto.request.CreateRoleRequest;
import com.shuklaji.apiaura.role.dto.request.SetRolePermissionsRequest;
import com.shuklaji.apiaura.role.dto.request.UpdateRoleRequest;
import com.shuklaji.apiaura.role.dto.response.RoleResponse;
import com.shuklaji.apiaura.role.service.RolePermissionService;
import com.shuklaji.apiaura.role.service.RoleService;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Modular REST controller for role lifecycle management and role-permission bindings.
 */
@RestController
@RequestMapping("/roles")
@RequiredArgsConstructor
public class RoleController {

    private static final String READ_ROLE_GUARD =
            "hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('role:read') or hasAuthority('user:read')";
    private static final String READ_ROLE_PERMISSIONS_GUARD =
            "hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('role:read') or hasAuthority('permission:read')";

    private final RoleService roleService;
    private final RolePermissionService rolePermissionService;

    @GetMapping
    @PreAuthorize(READ_ROLE_GUARD)
    public ApiResponse<List<RoleResponse>> getAll(
            @RequestParam(required = false) UUID organizationId,
            @RequestParam(required = false) String scope
    ) {
        return ApiResponse.success(roleService.getAll(organizationId, scope));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('role:create')")
    public ResponseEntity<ApiResponse<RoleResponse>> create(
            @Valid @RequestBody CreateRoleRequest request
    ) {
        RoleResponse created = roleService.create(request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Role created", created));
    }

    @GetMapping("/{roleId}")
    @PreAuthorize(READ_ROLE_GUARD)
    public ApiResponse<RoleResponse> getById(
            @PathVariable UUID roleId,
            @RequestParam(defaultValue = "false") boolean includePermissions
    ) {
        return ApiResponse.success(roleService.getById(roleId, includePermissions));
    }

    @PatchMapping("/{roleId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('role:update')")
    public ApiResponse<RoleResponse> update(
            @PathVariable UUID roleId,
            @Valid @RequestBody UpdateRoleRequest request
    ) {
        return ApiResponse.success("Role updated", roleService.update(roleId, request));
    }

    @DeleteMapping("/{roleId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('role:delete')")
    public ApiResponse<Void> delete(@PathVariable UUID roleId) {
        roleService.delete(roleId);
        return ApiResponse.success("Role deleted");
    }

    @GetMapping("/{roleId}/permissions")
    @PreAuthorize(READ_ROLE_PERMISSIONS_GUARD)
    public ApiResponse<List<PermissionResponse>> getPermissions(@PathVariable UUID roleId) {
        return ApiResponse.success(rolePermissionService.getRolePermissions(roleId));
    }

    @PutMapping("/{roleId}/permissions")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('role:update')")
    public ApiResponse<List<PermissionResponse>> setPermissions(
            @PathVariable UUID roleId,
            @Valid @RequestBody SetRolePermissionsRequest request
    ) {
        return ApiResponse.success(
                "Role permissions updated",
                rolePermissionService.setRolePermissions(roleId, request.getPermissionIds())
        );
    }

    @PutMapping("/{roleId}/permissions/{permissionId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('role:update')")
    public ApiResponse<Void> grantPermission(
            @PathVariable UUID roleId,
            @PathVariable UUID permissionId
    ) {
        rolePermissionService.grantPermission(roleId, permissionId);
        return ApiResponse.success("Permission granted");
    }

    @DeleteMapping("/{roleId}/permissions/{permissionId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('role:update')")
    public ApiResponse<Void> revokePermission(
            @PathVariable UUID roleId,
            @PathVariable UUID permissionId
    ) {
        rolePermissionService.revokePermission(roleId, permissionId);
        return ApiResponse.success("Permission revoked");
    }
}
