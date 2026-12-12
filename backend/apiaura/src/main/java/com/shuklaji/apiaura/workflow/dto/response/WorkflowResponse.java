package com.shuklaji.apiaura.workflow.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class WorkflowResponse {
    private UUID id;
    private UUID projectId;
    private UUID environmentId;
    private String name;
    private String description;
    private boolean stopOnFailure;
    private UUID createdBy;
    private List<WorkflowStepResponse> steps;
    private Instant createdAt;
    private Instant updatedAt;
}
