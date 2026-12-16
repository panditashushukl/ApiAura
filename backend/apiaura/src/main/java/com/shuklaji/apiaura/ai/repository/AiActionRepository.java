package com.shuklaji.apiaura.ai.repository;

import com.shuklaji.apiaura.ai.entity.AiAction;
import com.shuklaji.apiaura.ai.enums.AiActionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiActionRepository extends JpaRepository<AiAction, UUID> {

    @EntityGraph(attributePaths = {"session", "project", "message"})
    List<AiAction> findAllBySessionIdOrderByCreatedAtDesc(UUID sessionId);

    @EntityGraph(attributePaths = {"session", "project", "message"})
    List<AiAction> findAllBySessionIdAndStatusOrderByCreatedAtAsc(UUID sessionId, AiActionStatus status);

    @EntityGraph(attributePaths = {"session", "project", "message"})
    List<AiAction> findAllByIdInAndSessionId(List<UUID> ids, UUID sessionId);

    @EntityGraph(attributePaths = {"session", "session.user", "session.project", "project", "project.organization"})
    Optional<AiAction> findWithDetailsById(UUID id);
}
