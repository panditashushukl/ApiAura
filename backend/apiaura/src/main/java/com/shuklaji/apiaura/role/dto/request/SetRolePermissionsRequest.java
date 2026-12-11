package com.shuklaji.apiaura.role.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

/**
 * Request payload for replacing the full set of permissions granted to a role.
 */
@Getter
@Setter
public class SetRolePermissionsRequest {

    @NotNull(message = "permissionIds must not be null")
    private List<UUID> permissionIds;
}
