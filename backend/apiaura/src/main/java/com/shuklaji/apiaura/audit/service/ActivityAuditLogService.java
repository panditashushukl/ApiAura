package com.shuklaji.apiaura.audit.service;

import com.shuklaji.apiaura.audit.dto.response.AuditLogResponse;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.response.CursorPageResponse;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.project.dto.response.ProjectResponse;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ActivityAuditLogService {

    List<ProjectResponse> getAuditableProjects(UUID userId);

    PageResponse<AuditLogResponse> getByProject(
            UUID projectId,
            UUID userId,
            AuditEntityType entityType,
            UUID entityId,
            UUID actorId,
            String actorRole,
            AuditAction action,
            Instant from,
            Instant to,
            String search,
            int page,
            int size
    );

    CursorPageResponse<AuditLogResponse> getByProjectCursor(
            UUID projectId,
            UUID userId,
            AuditEntityType entityType,
            UUID entityId,
            UUID actorId,
            String actorRole,
            AuditAction action,
            Instant from,
            Instant to,
            String search,
            String cursor,
            int size
    );

    PageResponse<AuditLogResponse> getByEntity(
            AuditEntityType entityType,
            UUID entityId,
            UUID userId,
            int page,
            int size
    );

    String exportProjectCsv(UUID projectId, UUID userId);
}
