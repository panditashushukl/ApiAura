package com.shuklaji.apiaura.ai.entity;

import com.shuklaji.apiaura.ai.enums.AiSessionStatus;
import com.shuklaji.apiaura.common.entity.BaseEntity;
import com.shuklaji.apiaura.environment.entity.Environment;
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

@Getter
@Setter
@Entity
@Table(
        name = "ai_chat_sessions",
        indexes = {
                @Index(name = "idx_ai_chat_sessions_project_user_updated", columnList = "project_id, user_id, updated_at"),
                @Index(name = "idx_ai_chat_sessions_user_updated", columnList = "user_id, updated_at")
        }
)
public class AiChatSession extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "environment_id")
    private Environment environment;

    @Column(name = "thread_id", nullable = false, unique = true, length = 120)
    private String threadId;

    @Column(nullable = false, length = 200)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private AiSessionStatus status = AiSessionStatus.ACTIVE;
}
