package com.shuklaji.apiaura.workflow.dto.response;

import com.shuklaji.apiaura.common.enums.HttpMethod;
import lombok.Builder;
import lombok.Getter;

import java.util.Map;
import java.util.UUID;

@Getter
@Builder
public class WorkflowStepExecutionResult {
    private UUID stepId;
    private Integer stepOrder;
    private UUID apiId;
    private String apiName;
    private HttpMethod method;
    private String resolvedUrl;
    private boolean passed;
    private Integer statusCode;
    private Integer expectedStatus;
    private long durationMs;
    private long sizeBytes;
    private Map<String, Object> extractedVariables;
    private String responseBody;
    private String error;
}
