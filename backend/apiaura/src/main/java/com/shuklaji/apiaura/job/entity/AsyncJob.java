package com.shuklaji.apiaura.job.entity;

import com.shuklaji.apiaura.common.entity.BaseEntity;
import com.shuklaji.apiaura.job.enums.AsyncJobStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "async_jobs")
public class AsyncJob extends BaseEntity {

    @Column(name = "organization_id")
    private UUID organizationId;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "job_type", nullable = false, length = 60)
    private String jobType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AsyncJobStatus status = AsyncJobStatus.PENDING;

    @Column(nullable = false)
    private int progress = 0;

    @Column(name = "idempotency_key", length = 120)
    private String idempotencyKey;

    @Column(name = "content_type", length = 100)
    private String contentType;

    @Column(name = "file_name", length = 200)
    private String fileName;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "result_meta", columnDefinition = "jsonb")
    private Map<String, Object> resultMeta;

    @Column(name = "result_content", columnDefinition = "text")
    private String resultContent;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount = 0;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "completed_at")
    private Instant completedAt;
}
