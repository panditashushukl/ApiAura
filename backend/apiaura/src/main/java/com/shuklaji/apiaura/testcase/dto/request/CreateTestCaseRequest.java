package com.shuklaji.apiaura.testcase.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;
import java.util.UUID;

@Getter
@Setter
public class CreateTestCaseRequest {

    @NotNull(message = "API ID is required")
    private UUID apiId;

    @NotBlank(message = "Test case name is required")
    @Size(max = 150, message = "Test case name must be at most 150 characters")
    private String name;

    @Size(max = 1000, message = "Description must be at most 1000 characters")
    private String description;

    private Integer expectedStatus;
    private Map<String, Object> assertions;
    private Map<String, Object> inputOverrides;
    private Boolean enabled = true;
}
