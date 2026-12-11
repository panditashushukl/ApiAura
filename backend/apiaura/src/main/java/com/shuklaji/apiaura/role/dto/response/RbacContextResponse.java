package com.shuklaji.apiaura.role.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.Set;
import java.util.UUID;

/**
 * Effective RBAC context for an authenticated user in their active organization.
 */
@Getter
@Builder
public class RbacContextResponse {

    private UUID userId;
    private String email;
    private UUID organizationId;
    private Set<String> roles;
    private Set<String> permissions;
}
