package com.shuklaji.apiaura.role.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.role.dto.response.MemberRoleResponse;
import com.shuklaji.apiaura.role.dto.response.RbacContextResponse;
import com.shuklaji.apiaura.role.dto.response.RoleResponse;
import com.shuklaji.apiaura.role.service.MemberRoleService;
import com.shuklaji.apiaura.role.service.RbacQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Modular REST controller for multi-tenant member role assignments,
 * user-scoped role management, and effective RBAC context inspection.
 */
@RestController
@RequiredArgsConstructor
public class RbacController {

    private static final String READ_ASSIGNMENTS_GUARD =
            "hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('role:read') or hasAuthority('user:read')";
    private static final String MANAGE_ASSIGNMENTS_GUARD =
            "hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('role:assign') or hasAuthority('user:update')";

    private final MemberRoleService memberRoleService;
    private final RbacQueryService rbacQueryService;

    @GetMapping("/rbac/me")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<RbacContextResponse> getMyRbacContext() {
        return ApiResponse.success(rbacQueryService.getCurrentUserContext());
    }

    // --- Organization-scoped member RBAC endpoints ---

    @GetMapping("/organizations/{organizationId}/members/{userId}/roles")
    @PreAuthorize(READ_ASSIGNMENTS_GUARD)
    public ApiResponse<List<RoleResponse>> getMemberRoles(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId
    ) {
        return ApiResponse.success(memberRoleService.getMemberRoles(organizationId, userId));
    }

    @GetMapping("/organizations/{organizationId}/members/{userId}/role-assignments")
    @PreAuthorize(READ_ASSIGNMENTS_GUARD)
    public ApiResponse<List<MemberRoleResponse>> getMemberRoleAssignments(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId
    ) {
        return ApiResponse.success(memberRoleService.getMemberRoleAssignments(organizationId, userId));
    }

    @PutMapping("/organizations/{organizationId}/members/{userId}/roles/{roleId}")
    @PreAuthorize(MANAGE_ASSIGNMENTS_GUARD)
    public ApiResponse<MemberRoleResponse> assignMemberRole(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId,
            @PathVariable UUID roleId
    ) {
        return ApiResponse.success(
                "Role assigned to organization member",
                memberRoleService.assignRole(organizationId, userId, roleId)
        );
    }

    @DeleteMapping("/organizations/{organizationId}/members/{userId}/roles/{roleId}")
    @PreAuthorize(MANAGE_ASSIGNMENTS_GUARD)
    public ApiResponse<Void> removeMemberRole(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId,
            @PathVariable UUID roleId
    ) {
        memberRoleService.removeRole(organizationId, userId, roleId);
        return ApiResponse.success("Role removed from organization member");
    }

    @PutMapping("/organizations/{organizationId}/members/{userId}/roles")
    @PreAuthorize(MANAGE_ASSIGNMENTS_GUARD)
    public ApiResponse<List<RoleResponse>> setMemberRoles(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId,
            @RequestBody List<UUID> roleIds
    ) {
        return ApiResponse.success(
                "Organization member roles updated",
                memberRoleService.setMemberRoles(organizationId, userId, roleIds)
        );
    }

    @GetMapping("/organizations/{organizationId}/members/{userId}/permissions")
    @PreAuthorize(READ_ASSIGNMENTS_GUARD)
    public ApiResponse<List<PermissionResponse>> getMemberPermissions(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId
    ) {
        return ApiResponse.success(memberRoleService.getMemberEffectivePermissions(organizationId, userId));
    }

    // --- User-scoped convenience endpoints (resolves active or explicit organization) ---

    @GetMapping("/users/{userId}/roles")
    @PreAuthorize(READ_ASSIGNMENTS_GUARD)
    public ApiResponse<List<RoleResponse>> getUserRoles(
            @PathVariable UUID userId,
            @RequestParam(required = false) UUID organizationId
    ) {
        return ApiResponse.success(memberRoleService.getUserRoles(userId, organizationId));
    }

    @PutMapping("/users/{userId}/roles/{roleId}")
    @PreAuthorize(MANAGE_ASSIGNMENTS_GUARD)
    public ApiResponse<MemberRoleResponse> assignUserRole(
            @PathVariable UUID userId,
            @PathVariable UUID roleId,
            @RequestParam(required = false) UUID organizationId
    ) {
        return ApiResponse.success(
                "Role assigned to user",
                memberRoleService.assignRoleForUser(userId, roleId, organizationId)
        );
    }

    @DeleteMapping("/users/{userId}/roles/{roleId}")
    @PreAuthorize(MANAGE_ASSIGNMENTS_GUARD)
    public ApiResponse<Void> removeUserRole(
            @PathVariable UUID userId,
            @PathVariable UUID roleId,
            @RequestParam(required = false) UUID organizationId
    ) {
        memberRoleService.removeRoleForUser(userId, roleId, organizationId);
        return ApiResponse.success("Role removed from user");
    }

    @PutMapping("/users/{userId}/roles")
    @PreAuthorize(MANAGE_ASSIGNMENTS_GUARD)
    public ApiResponse<List<RoleResponse>> setUserRoles(
            @PathVariable UUID userId,
            @RequestParam(required = false) UUID organizationId,
            @RequestBody List<UUID> roleIds
    ) {
        return ApiResponse.success(
                "User roles updated",
                memberRoleService.setUserRoles(userId, roleIds, organizationId)
        );
    }

    @GetMapping("/users/{userId}/permissions")
    @PreAuthorize(READ_ASSIGNMENTS_GUARD)
    public ApiResponse<List<PermissionResponse>> getUserPermissions(
            @PathVariable UUID userId,
            @RequestParam(required = false) UUID organizationId
    ) {
        return ApiResponse.success(memberRoleService.getUserEffectivePermissions(userId, organizationId));
    }
}
