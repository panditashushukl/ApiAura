package com.shuklaji.apiaura.environment.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.Map;

@Getter
@Setter
public class UpdateEnvironmentRequest {

    @Size(max = 100, message = "Environment name must be at most 100 characters")
    private String name;

    @Size(max = 500, message = "Description must be at most 500 characters")
    private String description;

    private Map<String, Object> variables;

    private List<String> disabledVariables;

    private Boolean isDefault;
}
