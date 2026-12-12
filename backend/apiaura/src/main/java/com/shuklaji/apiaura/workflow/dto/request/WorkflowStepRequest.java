package com.shuklaji.apiaura.workflow.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;
import java.util.UUID;

@Getter
@Setter
public class WorkflowStepRequest {

    @NotNull(message = "API ID is required")
    private UUID apiId;

    private Integer stepOrder;

    private Boolean enabled = true;

    @Min(value = 0, message = "Delay must be non-negative")
    @Max(value = 10000, message = "Delay must be at most 10000 ms")
    private Integer delayMs = 0;

    private Integer expectedStatus;

    private Map<String, Object> extractVariables;

    private Map<String, Object> headerOverrides;

    private Map<String, Object> queryParamOverrides;

    private String bodyOverride;

    private Boolean continueOnError = false;
}
