package com.shuklaji.apiaura.role.dto.response;

import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.permission.entity.RolePermission;
import com.shuklaji.apiaura.role.entity.Role;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * External API representation of a {@link Role}.
 */
@Getter
@Builder
public class RoleResponse {

    private UUID id;
    private String name;
    private String code;
    private String description;
    private boolean systemRole;
    private UUID organizationId;
    private String organizationName;
    private Instant createdAt;
    private Instant updatedAt;
    private List<PermissionResponse> permissions;

    public static RoleResponse from(Role role) {
        return baseBuilder(role).build();
    }

    public static RoleResponse fromWithPermissions(Role role) {
        List<PermissionResponse> permissionResponses = role.getRolePermissions().stream()
                .map(RolePermission::getPermission)
                .filter(permission -> permission != null && !PermissionResponse.isWildcard(permission))
                .map(PermissionResponse::from)
                .sorted(Comparator.comparing(PermissionResponse::getCode, String.CASE_INSENSITIVE_ORDER))
                .toList();

        return baseBuilder(role)
                .permissions(permissionResponses)
                .build();
    }

    private static RoleResponseBuilder baseBuilder(Role role) {
        UUID orgId = role.getOrganization() != null ? role.getOrganization().getId() : null;
        String orgName = role.getOrganization() != null ? role.getOrganization().getName() : null;

        return RoleResponse.builder()
                .id(role.getId())
                .name(role.getName())
                .code(role.getCode())
                .description(role.getDescription())
                .systemRole(role.isSystemRole())
                .organizationId(orgId)
                .organizationName(orgName)
                .createdAt(role.getCreatedAt())
                .updatedAt(role.getUpdatedAt());
    }
}
