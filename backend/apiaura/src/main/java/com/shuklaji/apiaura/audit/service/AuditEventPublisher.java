package com.shuklaji.apiaura.audit.service;

import com.shuklaji.apiaura.audit.event.ProjectAuditEvent;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.UUID;

/**
 * Facade for publishing structured change and execution audit events from domain services.
 */
@Component
@RequiredArgsConstructor
public class AuditEventPublisher {

    private final ApplicationEventPublisher eventPublisher;

    public void publishChange(
            UUID organizationId,
            UUID projectId,
            AuditEntityType entityType,
            UUID entityId,
            String entityName,
            AuditAction action,
            UUID actorId,
            Map<String, Object> beforeState,
            Map<String, Object> afterState
    ) {
        publishChange(
                organizationId,
                projectId,
                entityType,
                entityId,
                entityName,
                action,
                actorId,
                null,
                beforeState,
                afterState
        );
    }

    public void publishChange(
            UUID organizationId,
            UUID projectId,
            AuditEntityType entityType,
            UUID entityId,
            String entityName,
            AuditAction action,
            UUID actorId,
            String explicitRole,
            Map<String, Object> beforeState,
            Map<String, Object> afterState
    ) {
        if (projectId == null) {
            return;
        }
        eventPublisher.publishEvent(new ProjectAuditEvent(
                organizationId,
                projectId,
                entityType,
                entityId,
                truncate(entityName, 200),
                action,
                actorId,
                explicitRole,
                beforeState,
                afterState,
                false
        ));
    }

    public void publishExecution(
            UUID organizationId,
            UUID projectId,
            AuditEntityType entityType,
            UUID entityId,
            String entityName,
            UUID actorId,
            String explicitRole,
            Map<String, Object> summaryState
    ) {
        if (projectId == null) {
            return;
        }
        eventPublisher.publishEvent(new ProjectAuditEvent(
                organizationId,
                projectId,
                entityType,
                entityId,
                truncate(entityName, 200),
                AuditAction.EXECUTED,
                actorId,
                explicitRole,
                null,
                summaryState,
                true
        ));
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }
}
