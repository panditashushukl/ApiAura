package com.shuklaji.apiaura.workflow.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class UpdateWorkflowRequest {

    private UUID environmentId;

    /** Set to true to explicitly clear the assigned environment back to Project Default / None. */
    private Boolean clearEnvironment;

    @Size(max = 150, message = "Workflow name must be at most 150 characters")
    private String name;

    @Size(max = 1000, message = "Description must be at most 1000 characters")
    private String description;

    private Boolean stopOnFailure;

    @Valid
    private List<WorkflowStepRequest> steps;
}
