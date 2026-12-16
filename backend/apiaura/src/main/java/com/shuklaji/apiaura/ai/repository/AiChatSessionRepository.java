package com.shuklaji.apiaura.ai.repository;

import com.shuklaji.apiaura.ai.entity.AiChatSession;
import com.shuklaji.apiaura.ai.enums.AiSessionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiChatSessionRepository extends JpaRepository<AiChatSession, UUID> {

    @EntityGraph(attributePaths = {"project", "environment"})
    List<AiChatSession> findAllByProjectIdAndUserIdAndStatusNotOrderByUpdatedAtDesc(
            UUID projectId,
            UUID userId,
            AiSessionStatus excludedStatus
    );

    @EntityGraph(attributePaths = {"project", "environment", "user"})
    Optional<AiChatSession> findByIdAndUserId(UUID sessionId, UUID userId);

    @EntityGraph(attributePaths = {"project", "environment", "user"})
    Optional<AiChatSession> findWithDetailsById(UUID sessionId);

    Optional<AiChatSession> findByThreadId(String threadId);
}
