package com.shuklaji.apiaura.execution.dto.response;

import com.shuklaji.apiaura.common.enums.HttpMethod;
import com.shuklaji.apiaura.execution.entity.ExecutionLog;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * Public API contract for execution logs; prevents exposing the JPA persistence entity directly.
 */
@Getter
@Builder
@AllArgsConstructor
public class ExecutionLogResponse {

    private UUID id;
    private UUID projectId;
    private UUID apiId;
    private UUID workflowId;
    private HttpMethod method;
    private String resolvedUrl;
    private Integer statusCode;
    private boolean success;
    private long durationMs;
    private long sizeBytes;
    private String responseBody;
    private String error;
    private Instant createdAt;

    public static ExecutionLogResponse fromEntity(ExecutionLog entity) {
        return ExecutionLogResponse.builder()
                .id(entity.getId())
                .projectId(entity.getProjectId())
                .apiId(entity.getApiId())
                .workflowId(entity.getWorkflowId())
                .method(entity.getMethod())
                .resolvedUrl(entity.getResolvedUrl())
                .statusCode(entity.getStatusCode())
                .success(entity.isSuccess())
                .durationMs(entity.getDurationMs())
                .sizeBytes(entity.getSizeBytes())
                .responseBody(entity.getResponseBody())
                .error(entity.getError())
                .createdAt(entity.getCreatedAt())
                .build();
    }
}
