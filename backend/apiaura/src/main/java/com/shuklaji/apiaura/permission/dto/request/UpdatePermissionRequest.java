package com.shuklaji.apiaura.permission.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Request payload for updating non-key metadata on a permission definition.
 */
@Getter
@Setter
public class UpdatePermissionRequest {

    @Size(max = 150, message = "Permission name must not exceed 150 characters")
    private String name;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;
}
