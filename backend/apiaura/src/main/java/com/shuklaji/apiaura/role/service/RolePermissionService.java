package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;

import java.util.List;
import java.util.UUID;

/**
 * Modular service contract for managing permissions granted to RBAC roles.
 */
public interface RolePermissionService {

    List<PermissionResponse> getRolePermissions(UUID roleId);

    void grantPermission(UUID roleId, UUID permissionId);

    void revokePermission(UUID roleId, UUID permissionId);

    List<PermissionResponse> setRolePermissions(UUID roleId, List<UUID> permissionIds);
}
