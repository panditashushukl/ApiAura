package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.role.dto.response.RbacContextResponse;

import java.util.UUID;

/**
 * Modular read-only service for inspecting current-user RBAC context and checking permissions.
 */
public interface RbacQueryService {

    RbacContextResponse getCurrentUserContext();

    boolean hasPermission(UUID userId, UUID organizationId, String permissionCode);
}
