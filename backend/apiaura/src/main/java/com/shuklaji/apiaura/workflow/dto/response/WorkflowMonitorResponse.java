package com.shuklaji.apiaura.workflow.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class WorkflowMonitorResponse {
    private UUID id;
    private UUID workflowId;
    private String workflowName;
    private String name;
    private String cronExpression;
    private boolean enabled;
    private String alertEmail;
    private Instant lastRunAt;
    private String lastStatus;
    private String lastSummary;
    private Instant createdAt;
}
