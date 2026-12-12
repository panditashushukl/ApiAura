package com.shuklaji.apiaura.workflow.repository;

import com.shuklaji.apiaura.workflow.entity.WorkflowStep;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkflowStepRepository extends JpaRepository<WorkflowStep, UUID> {

    List<WorkflowStep> findAllByWorkflowIdOrderByStepOrderAsc(UUID workflowId);
}
