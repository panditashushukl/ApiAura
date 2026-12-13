package com.shuklaji.apiaura.workflow.entity;

import com.shuklaji.apiaura.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@Entity
@Table(
        name = "workflow_monitors",
        indexes = {
                @Index(name = "idx_workflow_monitors_workflow_id", columnList = "workflow_id"),
                @Index(name = "idx_workflow_monitors_enabled", columnList = "enabled")
        }
)
public class WorkflowMonitor extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workflow_id", nullable = false)
    private Workflow workflow;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "cron_expression", nullable = false, length = 100)
    private String cronExpression;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "alert_email", length = 255)
    private String alertEmail;

    @Column(name = "last_run_at")
    private Instant lastRunAt;

    @Column(name = "last_status", length = 30)
    private String lastStatus;

    @Column(name = "last_summary", length = 500)
    private String lastSummary;
}
