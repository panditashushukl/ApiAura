package com.shuklaji.apiaura.execution.repository;

import com.shuklaji.apiaura.execution.entity.ExecutionLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ExecutionLogRepository extends JpaRepository<ExecutionLog, UUID> {

    List<ExecutionLog> findTop50ByUserIdOrderByCreatedAtDesc(UUID userId);

    List<ExecutionLog> findTop50ByProjectIdOrderByCreatedAtDesc(UUID projectId);

    void deleteAllByProjectId(UUID projectId);
}
