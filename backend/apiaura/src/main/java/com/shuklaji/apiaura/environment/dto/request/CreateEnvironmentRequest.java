package com.shuklaji.apiaura.environment.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Getter
@Setter
public class CreateEnvironmentRequest {

    @NotNull(message = "Project ID is required")
    private UUID projectId;

    @NotBlank(message = "Environment name is required")
    @Size(max = 100, message = "Environment name must be at most 100 characters")
    private String name;

    @Size(max = 500, message = "Description must be at most 500 characters")
    private String description;

    private Map<String, Object> variables = new HashMap<>();

    private List<String> disabledVariables = new ArrayList<>();

    private Boolean isDefault = false;
}
