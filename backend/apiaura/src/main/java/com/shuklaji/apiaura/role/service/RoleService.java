package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.role.dto.request.CreateRoleRequest;
import com.shuklaji.apiaura.role.dto.request.UpdateRoleRequest;
import com.shuklaji.apiaura.role.dto.response.RoleResponse;

import java.util.List;
import java.util.UUID;

/**
 * Modular service contract for system and organization-scoped role CRUD operations.
 */
public interface RoleService {

    RoleResponse create(CreateRoleRequest request);

    RoleResponse getById(UUID roleId, boolean includePermissions);

    List<RoleResponse> getAll(UUID organizationId, String scope);

    RoleResponse update(UUID roleId, UpdateRoleRequest request);

    void delete(UUID roleId);
}
