package com.shuklaji.apiaura.role.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

/**
 * Request payload for creating a system-scoped or organization-scoped RBAC role.
 */
@Getter
@Setter
public class CreateRoleRequest {

    @NotBlank(message = "Role name is required")
    @Size(max = 100, message = "Role name must not exceed 100 characters")
    private String name;

    @NotBlank(message = "Role code is required")
    @Size(max = 100, message = "Role code must not exceed 100 characters")
    @Pattern(
            regexp = "^[a-zA-Z0-9_-]+$",
            message = "Role code may only contain alphanumeric characters, '_', or '-'"
    )
    private String code;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;

    private boolean systemRole;

    private UUID organizationId;

    /**
     * Optional initial permissions to grant atomically when creating the role.
     */
    private List<UUID> permissionIds;
}
