package com.shuklaji.apiaura.audit.controller;

import com.shuklaji.apiaura.audit.dto.response.AuditLogResponse;
import com.shuklaji.apiaura.audit.service.ActivityAuditLogService;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.response.CursorPageResponse;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.job.dto.response.AsyncJobResponse;
import com.shuklaji.apiaura.job.service.AsyncJobService;
import com.shuklaji.apiaura.project.dto.response.ProjectResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/audit-logs")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
public class ActivityAuditLogController {

    private final ActivityAuditLogService auditLogService;
    private final AsyncJobService asyncJobService;

    @GetMapping("/projects")
    public ApiResponse<List<ProjectResponse>> getAuditableProjects() {
        return ApiResponse.success(auditLogService.getAuditableProjects(SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/project/{projectId}")
    public ApiResponse<PageResponse<AuditLogResponse>> getByProject(
            @PathVariable UUID projectId,
            @RequestParam(required = false) AuditEntityType entityType,
            @RequestParam(required = false) UUID entityId,
            @RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) String actorRole,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        return ApiResponse.success(auditLogService.getByProject(
                projectId,
                SecurityUtils.getCurrentUserId(),
                entityType,
                entityId,
                actorId,
                actorRole,
                action,
                from,
                to,
                search,
                page,
                size
        ));
    }

    @GetMapping("/project/{projectId}/cursor")
    public ApiResponse<CursorPageResponse<AuditLogResponse>> getByProjectCursor(
            @PathVariable UUID projectId,
            @RequestParam(required = false) AuditEntityType entityType,
            @RequestParam(required = false) UUID entityId,
            @RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) String actorRole,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "25") int size
    ) {
        return ApiResponse.success(auditLogService.getByProjectCursor(
                projectId,
                SecurityUtils.getCurrentUserId(),
                entityType,
                entityId,
                actorId,
                actorRole,
                action,
                from,
                to,
                search,
                cursor,
                size
        ));
    }

    @GetMapping("/entity/{entityType}/{entityId}")
    public ApiResponse<PageResponse<AuditLogResponse>> getByEntity(
            @PathVariable AuditEntityType entityType,
            @PathVariable UUID entityId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.success(auditLogService.getByEntity(
                entityType,
                entityId,
                SecurityUtils.getCurrentUserId(),
                page,
                size
        ));
    }

    @GetMapping("/project/{projectId}/export")
    public ResponseEntity<String> exportCsv(@PathVariable UUID projectId) {
        String csv = auditLogService.exportProjectCsv(projectId, SecurityUtils.getCurrentUserId());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"project-audit-logs.csv\"")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(csv);
    }

    @PostMapping("/project/{projectId}/export-async")
    public ResponseEntity<ApiResponse<AsyncJobResponse>> exportCsvAsync(
            @PathVariable UUID projectId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        UUID orgId = SecurityUtils.getCurrentOrganizationId().orElse(null);

        // Verify authorization eagerly before queueing background job
        auditLogService.getByProject(projectId, userId, null, null, null, null, null, null, null, null, 0, 1);

        AsyncJobResponse job = asyncJobService.submitJob(
                userId,
                orgId,
                projectId,
                "AUDIT_CSV_EXPORT",
                idempotencyKey,
                () -> {
                    String csv = auditLogService.exportProjectCsv(projectId, userId);
                    long rowCount = Math.max(0, csv.lines().count() - 1);
                    return new AsyncJobService.JobOutput(
                            "text/csv",
                            "audit-logs-" + projectId + ".csv",
                            csv,
                            Map.of("projectId", projectId.toString(), "rowCount", rowCount)
                    );
                }
        );

        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.success("Audit CSV export scheduled", job));
    }
}
