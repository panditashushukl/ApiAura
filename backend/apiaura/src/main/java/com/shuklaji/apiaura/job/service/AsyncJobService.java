package com.shuklaji.apiaura.job.service;

import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.common.logging.MdcTaskDecorator;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.job.dto.response.AsyncJobResponse;
import com.shuklaji.apiaura.job.entity.AsyncJob;
import com.shuklaji.apiaura.job.enums.AsyncJobStatus;
import com.shuklaji.apiaura.job.repository.AsyncJobRepository;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;

/**
 * Coordinates idempotent, bounded-concurrency asynchronous background jobs (HTTP 202 Accepted)
 * with persistent status, progress updates, retry tracking, and user-isolated downloads.
 */
@Slf4j
@Service
public class AsyncJobService {

    private final AsyncJobRepository jobRepository;
    private final TransactionTemplate txTemplate;
    private final ThreadPoolTaskExecutor executor;

    public AsyncJobService(
            AsyncJobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            MdcTaskDecorator mdcTaskDecorator
    ) {
        this.jobRepository = jobRepository;
        this.txTemplate = new TransactionTemplate(transactionManager);
        this.executor = new ThreadPoolTaskExecutor();
        this.executor.setCorePoolSize(2);
        this.executor.setMaxPoolSize(6);
        this.executor.setQueueCapacity(100);
        this.executor.setThreadNamePrefix("apiaura-job-");
        this.executor.setTaskDecorator(mdcTaskDecorator);
        this.executor.initialize();
    }

    @PreDestroy
    public void shutdown() {
        executor.shutdown();
    }

    public record JobOutput(String contentType, String fileName, String content, Map<String, Object> metadata) {
    }

    public AsyncJobResponse submitJob(
            UUID userId,
            UUID organizationId,
            UUID projectId,
            String jobType,
            String idempotencyKey,
            Callable<JobOutput> task
    ) {
        String cleanKey = (idempotencyKey != null && !idempotencyKey.isBlank()) ? idempotencyKey.trim() : null;
        if (cleanKey != null) {
            Optional<AsyncJob> existing = jobRepository.findByUserIdAndIdempotencyKey(userId, cleanKey);
            if (existing.isPresent()) {
                return AsyncJobResponse.fromEntity(existing.get());
            }
        }

        AsyncJob saved = txTemplate.execute(status -> {
            AsyncJob job = new AsyncJob();
            job.setUserId(userId);
            job.setOrganizationId(organizationId);
            job.setProjectId(projectId);
            job.setJobType(jobType);
            job.setStatus(AsyncJobStatus.PENDING);
            job.setProgress(0);
            job.setIdempotencyKey(cleanKey);
            return jobRepository.saveAndFlush(job);
        });

        SecurityContext callerSecurityContext = SecurityContextHolder.getContext();
        SecurityContext snapshotContext = SecurityContextHolder.createEmptyContext();
        snapshotContext.setAuthentication(callerSecurityContext.getAuthentication());

        UUID jobId = saved.getId();
        executor.submit(() -> executeJob(jobId, snapshotContext, task));
        return AsyncJobResponse.fromEntity(saved);
    }

    private void executeJob(UUID jobId, SecurityContext securityContext, Callable<JobOutput> task) {
        txTemplate.executeWithoutResult(status -> jobRepository.findById(jobId).ifPresent(job -> {
            job.setStatus(AsyncJobStatus.RUNNING);
            job.setStartedAt(Instant.now());
            job.setAttemptCount(job.getAttemptCount() + 1);
            job.setProgress(15);
            jobRepository.saveAndFlush(job);
        }));

        SecurityContext previous = SecurityContextHolder.getContext();
        try {
            SecurityContextHolder.setContext(securityContext);
            JobOutput output = task.call();
            txTemplate.executeWithoutResult(status -> jobRepository.findById(jobId).ifPresent(job -> {
                job.setStatus(AsyncJobStatus.COMPLETED);
                job.setProgress(100);
                job.setContentType(output.contentType());
                job.setFileName(output.fileName());
                job.setResultContent(output.content());
                job.setResultMeta(output.metadata());
                job.setCompletedAt(Instant.now());
                jobRepository.saveAndFlush(job);
            }));
        } catch (Exception ex) {
            String message = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
            if (message.length() > 950) {
                message = message.substring(0, 950);
            }
            String finalMessage = message;
            log.warn("Async job {} failed: {}", jobId, finalMessage);
            txTemplate.executeWithoutResult(status -> jobRepository.findById(jobId).ifPresent(job -> {
                job.setStatus(AsyncJobStatus.FAILED);
                job.setErrorMessage(finalMessage);
                job.setCompletedAt(Instant.now());
                jobRepository.saveAndFlush(job);
            }));
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    @Transactional(readOnly = true)
    public AsyncJobResponse getJob(UUID jobId, UUID userId) {
        AsyncJob job = jobRepository.findByIdAndUserId(jobId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Background job not found"));
        return AsyncJobResponse.fromEntity(job);
    }

    @Transactional(readOnly = true)
    public AsyncJob getCompletedJobForDownload(UUID jobId, UUID userId) {
        AsyncJob job = jobRepository.findByIdAndUserId(jobId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Background job not found"));
        if (job.getStatus() != AsyncJobStatus.COMPLETED || job.getResultContent() == null) {
            throw new ResourceNotFoundException("Job result is not ready for download");
        }
        return job;
    }

    @Transactional(readOnly = true)
    public PageResponse<AsyncJobResponse> listUserJobs(UUID userId, int page, int size) {
        int clampedSize = Math.min(Math.max(size, 1), 50);
        Page<AsyncJob> result = jobRepository.findAllByUserIdOrderByCreatedAtDescIdDesc(
                userId, PageRequest.of(Math.max(page, 0), clampedSize)
        );
        return PageResponse.<AsyncJobResponse>builder()
                .content(result.getContent().stream().map(AsyncJobResponse::fromEntity).toList())
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .first(result.isFirst())
                .last(result.isLast())
                .build();
    }
}
