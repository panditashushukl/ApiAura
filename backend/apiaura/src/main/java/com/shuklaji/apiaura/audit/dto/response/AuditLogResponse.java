package com.shuklaji.apiaura.audit.dto.response;

import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Getter
@Builder
public class AuditLogResponse {
    private UUID id;
    private UUID organizationId;
    private UUID projectId;
    private AuditEntityType entityType;
    private UUID entityId;
    private String entityName;
    private AuditAction action;
    private UUID actorId;
    private String actorName;
    private String actorEmail;
    private String actorRole;
    private Map<String, Object> beforeState;
    private Map<String, Object> afterState;
    private List<Map<String, Object>> diff;
    private String traceId;
    private String ipAddress;
    private String userAgent;
    private Instant createdAt;
}
