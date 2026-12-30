package com.shuklaji.apiaura.environment.entity;

import com.shuklaji.apiaura.common.entity.BaseEntity;
import com.shuklaji.apiaura.project.entity.Project;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Getter
@Setter
@Entity
@Table(
        name = "environments",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_environments_project_name", columnNames = {"project_id", "name"})
        },
        indexes = {
                @Index(name = "idx_environments_project_id", columnList = "project_id")
        }
)
public class Environment extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb", nullable = false)
    private Map<String, Object> variables = new HashMap<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "disabled_variables", columnDefinition = "jsonb", nullable = false)
    private List<String> disabledVariables = new ArrayList<>();

    @Column(name = "is_default", nullable = false)
    private boolean isDefault = false;

    /**
     * Returns only active (non-disabled) variables for request/workflow interpolation.
     */
    public Map<String, Object> getActiveVariables() {
        if (variables == null || variables.isEmpty()) {
            return Collections.emptyMap();
        }
        if (disabledVariables == null || disabledVariables.isEmpty()) {
            return variables;
        }
        Set<String> disabled = new HashSet<>(disabledVariables);
        Map<String, Object> active = new LinkedHashMap<>();
        variables.forEach((k, v) -> {
            if (!disabled.contains(k)) {
                active.put(k, v);
            }
        });
        return active;
    }
}
