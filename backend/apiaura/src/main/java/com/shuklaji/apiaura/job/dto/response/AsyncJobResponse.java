package com.shuklaji.apiaura.job.dto.response;

import com.shuklaji.apiaura.job.entity.AsyncJob;
import com.shuklaji.apiaura.job.enums.AsyncJobStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor
public class AsyncJobResponse {

    private UUID id;
    private UUID projectId;
    private String jobType;
    private AsyncJobStatus status;
    private int progress;
    private String contentType;
    private String fileName;
    private Map<String, Object> resultMeta;
    private String errorMessage;
    private int attemptCount;
    private Instant startedAt;
    private Instant completedAt;
    private Instant createdAt;
    private Instant updatedAt;
    private boolean hasDownload;

    public static AsyncJobResponse fromEntity(AsyncJob job) {
        return AsyncJobResponse.builder()
                .id(job.getId())
                .projectId(job.getProjectId())
                .jobType(job.getJobType())
                .status(job.getStatus())
                .progress(job.getProgress())
                .contentType(job.getContentType())
                .fileName(job.getFileName())
                .resultMeta(job.getResultMeta())
                .errorMessage(job.getErrorMessage())
                .attemptCount(job.getAttemptCount())
                .startedAt(job.getStartedAt())
                .completedAt(job.getCompletedAt())
                .createdAt(job.getCreatedAt())
                .updatedAt(job.getUpdatedAt())
                .hasDownload(job.getStatus() == AsyncJobStatus.COMPLETED && job.getResultContent() != null)
                .build();
    }
}
