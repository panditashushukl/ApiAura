package com.shuklaji.apiaura.execution.repository;

import com.shuklaji.apiaura.execution.entity.ExecutionLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.UUID;

public interface ExecutionLogRepository
        extends JpaRepository<ExecutionLog, UUID>, JpaSpecificationExecutor<ExecutionLog> {

    List<ExecutionLog> findTop50ByUserIdOrderByCreatedAtDesc(UUID userId);

    List<ExecutionLog> findTop50ByProjectIdOrderByCreatedAtDesc(UUID projectId);

    void deleteAllByProjectId(UUID projectId);
}
