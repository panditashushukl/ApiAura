package com.shuklaji.apiaura.ai.repository;

import com.shuklaji.apiaura.ai.entity.AiMessage;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AiMessageRepository extends JpaRepository<AiMessage, UUID> {

    @EntityGraph(attributePaths = {"session"})
    List<AiMessage> findAllBySessionIdOrderByCreatedAtAsc(UUID sessionId);
}
