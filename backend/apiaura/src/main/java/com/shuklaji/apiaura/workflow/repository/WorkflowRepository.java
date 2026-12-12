package com.shuklaji.apiaura.workflow.repository;

import com.shuklaji.apiaura.workflow.entity.Workflow;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface WorkflowRepository extends JpaRepository<Workflow, UUID> {

    List<Workflow> findAllByProjectIdOrderByCreatedAtDesc(UUID projectId);
}
