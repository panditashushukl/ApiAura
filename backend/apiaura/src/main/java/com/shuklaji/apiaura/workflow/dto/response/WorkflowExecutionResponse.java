package com.shuklaji.apiaura.workflow.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Getter
@Builder
public class WorkflowExecutionResponse {
    private UUID workflowId;
    private String workflowName;
    private boolean success;
    private int totalSteps;
    private int executedSteps;
    private int passedSteps;
    private int failedSteps;
    private long totalDurationMs;
    private Map<String, Object> finalVariables;
    private List<WorkflowStepExecutionResult> stepResults;
}
