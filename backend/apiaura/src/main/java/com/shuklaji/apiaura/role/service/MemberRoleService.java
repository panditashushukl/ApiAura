package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.role.dto.response.MemberRoleResponse;
import com.shuklaji.apiaura.role.dto.response.RoleResponse;

import java.util.List;
import java.util.UUID;

/**
 * Modular service contract for managing organization-member role assignments
 * and resolving effective tenant permissions.
 */
public interface MemberRoleService {

    MemberRoleResponse assignRole(UUID organizationId, UUID userId, UUID roleId);

    void removeRole(UUID organizationId, UUID userId, UUID roleId);

    List<RoleResponse> setMemberRoles(UUID organizationId, UUID userId, List<UUID> roleIds);

    List<RoleResponse> getMemberRoles(UUID organizationId, UUID userId);

    List<MemberRoleResponse> getMemberRoleAssignments(UUID organizationId, UUID userId);

    List<PermissionResponse> getMemberEffectivePermissions(UUID organizationId, UUID userId);

    MemberRoleResponse assignRoleForUser(UUID userId, UUID roleId, UUID organizationId);

    void removeRoleForUser(UUID userId, UUID roleId, UUID organizationId);

    List<RoleResponse> setUserRoles(UUID userId, List<UUID> roleIds, UUID organizationId);

    List<RoleResponse> getUserRoles(UUID userId, UUID organizationId);

    List<PermissionResponse> getUserEffectivePermissions(UUID userId, UUID organizationId);
}
