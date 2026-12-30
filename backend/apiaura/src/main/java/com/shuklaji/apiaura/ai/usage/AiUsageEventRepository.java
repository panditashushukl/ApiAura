package com.shuklaji.apiaura.ai.usage;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface AiUsageEventRepository
        extends JpaRepository<AiUsageEvent, UUID>, JpaSpecificationExecutor<AiUsageEvent> {

    List<AiUsageEvent> findAllByCreatedAtAfterOrderByCreatedAtDesc(Instant since);
}
