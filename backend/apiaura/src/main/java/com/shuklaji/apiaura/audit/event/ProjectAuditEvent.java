package com.shuklaji.apiaura.audit.event;

import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;

import java.util.Map;
import java.util.UUID;

/**
 * Domain event published whenever a workspace entity is created, modified, deleted, or executed.
 */
public record ProjectAuditEvent(
        UUID organizationId,
        UUID projectId,
        AuditEntityType entityType,
        UUID entityId,
        String entityName,
        AuditAction action,
        UUID actorId,
        String explicitRole,
        Map<String, Object> beforeState,
        Map<String, Object> afterState,
        boolean asyncExecution
) {
}
