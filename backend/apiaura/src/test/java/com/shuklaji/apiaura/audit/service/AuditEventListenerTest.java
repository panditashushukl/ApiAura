package com.shuklaji.apiaura.audit.service;

import com.shuklaji.apiaura.audit.entity.ActivityAuditLog;
import com.shuklaji.apiaura.audit.event.ProjectAuditEvent;
import com.shuklaji.apiaura.audit.repository.ActivityAuditLogRepository;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuditEventListenerTest {

    @Mock
    private ActivityAuditLogRepository auditLogRepository;

    @Mock
    private AuditActorResolver actorResolver;

    @InjectMocks
    private AuditEventListener listener;

    @Test
    void shouldPersistAuditLogWithActorRoleAndRedactedDiff() {
        UUID projectId = UUID.randomUUID();
        UUID apiId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        when(actorResolver.resolve(actorId, projectId, null)).thenReturn(
                new AuditActorResolver.ActorContext(
                        actorId, "Alice", "alice@apiaura.test", "EDITOR", "trace-123", "127.0.0.1", "JUnit"
                )
        );

        ProjectAuditEvent event = new ProjectAuditEvent(
                null,
                projectId,
                AuditEntityType.API,
                apiId,
                "Login API",
                AuditAction.UPDATED,
                actorId,
                null,
                Map.of("url", "http://localhost:8080/login", "token", "old-secret"),
                Map.of("url", "https://api.prod.com/login", "token", "new-secret"),
                false
        );

        listener.onProjectAuditEvent(event);

        ArgumentCaptor<ActivityAuditLog> captor = ArgumentCaptor.forClass(ActivityAuditLog.class);
        verify(auditLogRepository).save(captor.capture());

        ActivityAuditLog saved = captor.getValue();
        assertThat(saved.getActorRole()).isEqualTo("EDITOR");
        assertThat(saved.getActorEmail()).isEqualTo("alice@apiaura.test");
        assertThat(saved.getTraceId()).isEqualTo("trace-123");
        assertThat(saved.getAfterState().get("token")).isEqualTo("***REDACTED***");
        assertThat(saved.getDiff()).hasSize(1);
        assertThat(saved.getDiff().get(0).get("field")).isEqualTo("url");
    }

    @Test
    void shouldSkipNoOpUpdateWithEmptyDiff() {
        UUID projectId = UUID.randomUUID();
        UUID folderId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        ProjectAuditEvent event = new ProjectAuditEvent(
                null,
                projectId,
                AuditEntityType.FOLDER,
                folderId,
                "Auth Folder",
                AuditAction.UPDATED,
                actorId,
                null,
                Map.of("name", "Auth Folder"),
                Map.of("name", "Auth Folder"),
                false
        );

        listener.onProjectAuditEvent(event);

        verify(auditLogRepository, never()).save(any());
    }
}
