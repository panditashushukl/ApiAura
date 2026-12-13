package com.shuklaji.apiaura.audit.service;

import com.shuklaji.apiaura.audit.entity.ActivityAuditLog;
import com.shuklaji.apiaura.audit.event.ProjectAuditEvent;
import com.shuklaji.apiaura.audit.repository.ActivityAuditLogRepository;
import com.shuklaji.apiaura.audit.util.AuditDiffUtil;
import com.shuklaji.apiaura.common.enums.AuditAction;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;
import java.util.Map;

/**
 * Persists {@link ProjectAuditEvent}s atomically before transaction commit (or immediately if no tx is active),
 * computing redacted before/after snapshots and field-level diffs.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuditEventListener {

    private final ActivityAuditLogRepository auditLogRepository;
    private final AuditActorResolver actorResolver;

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT, fallbackExecution = true)
    public void onProjectAuditEvent(ProjectAuditEvent event) {
        try {
            Map<String, Object> redactedBefore = AuditDiffUtil.redact(event.beforeState());
            Map<String, Object> redactedAfter = AuditDiffUtil.redact(event.afterState());
            List<Map<String, Object>> diff = AuditDiffUtil.computeDiff(redactedBefore, redactedAfter);

            // Avoid noisy no-op UPDATE entries when no tracked fields changed
            if (event.action() == AuditAction.UPDATED && diff.isEmpty()) {
                return;
            }

            AuditActorResolver.ActorContext actor = actorResolver.resolve(
                    event.actorId(),
                    event.projectId(),
                    event.explicitRole()
            );

            ActivityAuditLog record = new ActivityAuditLog();
            record.setOrganizationId(event.organizationId());
            record.setProjectId(event.projectId());
            record.setEntityType(event.entityType());
            record.setEntityId(event.entityId());
            record.setEntityName(event.entityName());
            record.setAction(event.action());
            record.setActorId(actor.actorId());
            record.setActorName(actor.actorName());
            record.setActorEmail(actor.actorEmail());
            record.setActorRole(actor.actorRole());
            record.setBeforeState(redactedBefore);
            record.setAfterState(redactedAfter);
            record.setDiff(diff);
            record.setTraceId(actor.traceId());
            record.setIpAddress(actor.ipAddress());
            record.setUserAgent(actor.userAgent());

            auditLogRepository.save(record);
        } catch (Exception ex) {
            log.warn("Failed to persist audit log for {} {}: {}", event.entityType(), event.entityId(), ex.getMessage());
        }
    }
}
