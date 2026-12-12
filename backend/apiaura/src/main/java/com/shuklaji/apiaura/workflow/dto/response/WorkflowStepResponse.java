package com.shuklaji.apiaura.workflow.dto.response;

import com.shuklaji.apiaura.common.enums.HttpMethod;
import lombok.Builder;
import lombok.Getter;

import java.util.Map;
import java.util.UUID;

@Getter
@Builder
public class WorkflowStepResponse {
    private UUID id;
    private UUID apiId;
    private String apiName;
    private HttpMethod apiMethod;
    private String apiUrl;
    private Integer stepOrder;
    private boolean enabled;
    private Integer delayMs;
    private Integer expectedStatus;
    private Map<String, Object> extractVariables;
    private Map<String, Object> headerOverrides;
    private Map<String, Object> queryParamOverrides;
    private String bodyOverride;
    private boolean continueOnError;
}
