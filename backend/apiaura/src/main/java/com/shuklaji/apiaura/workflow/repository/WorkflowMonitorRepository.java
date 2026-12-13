package com.shuklaji.apiaura.workflow.repository;

import com.shuklaji.apiaura.workflow.entity.WorkflowMonitor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkflowMonitorRepository extends JpaRepository<WorkflowMonitor, UUID> {

    List<WorkflowMonitor> findAllByWorkflowIdOrderByCreatedAtDesc(UUID workflowId);

    List<WorkflowMonitor> findAllByWorkflowProjectIdOrderByCreatedAtDesc(UUID projectId);

    List<WorkflowMonitor> findAllByEnabledTrue();
}
