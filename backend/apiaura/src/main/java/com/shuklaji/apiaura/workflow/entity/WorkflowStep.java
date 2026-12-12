package com.shuklaji.apiaura.workflow.entity;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Map;

@Getter
@Setter
@Entity
@Table(
        name = "workflow_steps",
        indexes = {
                @Index(name = "idx_workflow_steps_workflow_id", columnList = "workflow_id"),
                @Index(name = "idx_workflow_steps_api_id", columnList = "api_id")
        }
)
public class WorkflowStep extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workflow_id", nullable = false)
    private Workflow workflow;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "api_id", nullable = false)
    private ApiEndpoint api;

    @Column(name = "step_order", nullable = false)
    private Integer stepOrder = 0;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "delay_ms", nullable = false)
    private Integer delayMs = 0;

    @Column(name = "expected_status")
    private Integer expectedStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "extract_variables", columnDefinition = "jsonb")
    private Map<String, Object> extractVariables;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "header_overrides", columnDefinition = "jsonb")
    private Map<String, Object> headerOverrides;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "query_param_overrides", columnDefinition = "jsonb")
    private Map<String, Object> queryParamOverrides;

    @Column(name = "body_override", columnDefinition = "text")
    private String bodyOverride;

    @Column(name = "continue_on_error", nullable = false)
    private boolean continueOnError = false;
}
