package com.shuklaji.apiaura.audit.repository;

import com.shuklaji.apiaura.audit.entity.ActivityAuditLog;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

public interface ActivityAuditLogRepository
        extends JpaRepository<ActivityAuditLog, UUID>, JpaSpecificationExecutor<ActivityAuditLog> {

    Page<ActivityAuditLog> findAllByEntityTypeAndEntityIdOrderByCreatedAtDesc(
            AuditEntityType entityType,
            UUID entityId,
            Pageable pageable
    );
}
