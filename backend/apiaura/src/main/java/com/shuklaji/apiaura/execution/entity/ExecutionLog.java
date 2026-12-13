package com.shuklaji.apiaura.execution.entity;

import com.shuklaji.apiaura.common.entity.BaseEntity;
import com.shuklaji.apiaura.common.enums.HttpMethod;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(
        name = "execution_logs",
        indexes = {
                @Index(name = "idx_execution_logs_user_id", columnList = "user_id"),
                @Index(name = "idx_execution_logs_project_id", columnList = "project_id"),
                @Index(name = "idx_execution_logs_created_at", columnList = "created_at")
        }
)
public class ExecutionLog extends BaseEntity {

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "api_id")
    private UUID apiId;

    @Column(name = "workflow_id")
    private UUID workflowId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private HttpMethod method;

    @Column(name = "resolved_url", nullable = false, length = 2000)
    private String resolvedUrl;

    @Column(name = "status_code")
    private Integer statusCode;

    @Column(nullable = false)
    private boolean success;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "response_body", columnDefinition = "text")
    private String responseBody;

    @Column(columnDefinition = "text")
    private String error;
}
