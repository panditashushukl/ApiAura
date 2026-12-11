package com.shuklaji.apiaura.permission.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Request payload for creating a global RBAC permission definition.
 */
@Getter
@Setter
public class CreatePermissionRequest {

    @NotBlank(message = "Permission name is required")
    @Size(max = 150, message = "Permission name must not exceed 150 characters")
    private String name;

    @NotBlank(message = "Permission code is required")
    @Size(max = 150, message = "Permission code must not exceed 150 characters")
    @Pattern(
            regexp = "^[a-zA-Z0-9_.:-]+$",
            message = "Permission code may only contain alphanumeric characters, '_', '.', ':', or '-'"
    )
    private String code;

    @NotBlank(message = "Permission resource is required")
    @Size(max = 100, message = "Permission resource must not exceed 100 characters")
    @Pattern(
            regexp = "^[a-zA-Z0-9_-]+$",
            message = "Permission resource may only contain alphanumeric characters, '_', or '-'"
    )
    private String resource;

    @NotBlank(message = "Permission action is required")
    @Size(max = 100, message = "Permission action must not exceed 100 characters")
    @Pattern(
            regexp = "^[a-zA-Z0-9_-]+$",
            message = "Permission action may only contain alphanumeric characters, '_', or '-'"
    )
    private String action;

    @Size(max = 500, message = "Description must not exceed 500 characters")
    private String description;
}
