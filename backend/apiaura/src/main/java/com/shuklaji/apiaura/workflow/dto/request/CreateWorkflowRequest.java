package com.shuklaji.apiaura.workflow.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class CreateWorkflowRequest {

    @NotNull(message = "Project ID is required")
    private UUID projectId;

    private UUID environmentId;

    @NotBlank(message = "Workflow name is required")
    @Size(max = 150, message = "Workflow name must be at most 150 characters")
    private String name;

    @Size(max = 1000, message = "Description must be at most 1000 characters")
    private String description;

    private Boolean stopOnFailure = true;

    @Valid
    private List<WorkflowStepRequest> steps = new ArrayList<>();
}
