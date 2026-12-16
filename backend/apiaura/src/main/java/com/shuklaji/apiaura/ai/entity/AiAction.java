package com.shuklaji.apiaura.ai.entity;

import com.shuklaji.apiaura.ai.enums.AiActionRisk;
import com.shuklaji.apiaura.ai.enums.AiActionStatus;
import com.shuklaji.apiaura.common.entity.BaseEntity;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Getter
@Setter
@Entity
@Table(
        name = "ai_actions",
        indexes = {
                @Index(name = "idx_ai_actions_session_created", columnList = "session_id, created_at"),
                @Index(name = "idx_ai_actions_project_status", columnList = "project_id, status")
        }
)
public class AiAction extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false)
    private AiChatSession session;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "message_id")
    private AiMessage message;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "tool_name", nullable = false, length = 100)
    private String toolName;

    @Column(name = "tool_call_id", length = 120)
    private String toolCallId;

    @Column(name = "resource_type", length = 50)
    private String resourceType;

    @Column(name = "resource_id")
    private UUID resourceId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "action_payload", columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> actionPayload = new LinkedHashMap<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level", nullable = false, length = 20)
    private AiActionRisk riskLevel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AiActionStatus status = AiActionStatus.PENDING;

    @Column(name = "confirmation_required", nullable = false)
    private boolean confirmationRequired = false;

    @Column
    private Boolean confirmed;

    @Column(name = "confirmed_by")
    private UUID confirmedBy;

    @Column(name = "confirmed_at")
    private Instant confirmedAt;

    @Column(name = "checkpoint_id", length = 120)
    private String checkpointId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private Map<String, Object> result;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

    @Column(name = "executed_at")
    private Instant executedAt;
}
