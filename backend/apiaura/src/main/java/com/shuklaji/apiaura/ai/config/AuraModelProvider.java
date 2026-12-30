package com.shuklaji.apiaura.ai.config;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;

import java.util.Optional;
import java.util.UUID;

/**
 * Abstraction supplying the active LLM chat and streaming models for LangGraph4j nodes.
 */
public interface AuraModelProvider {

    record RoutingMetadata(
            String provider,
            String modelId,
            String qualifiedModelName,
            String capability,
            String routingReason,
            boolean fallbackUsed,
            boolean cacheHit
    ) {
        public static final RoutingMetadata NONE = new RoutingMetadata(null, null, null, null, null, false, false);
    }

    Optional<ChatModel> chatModel();

    Optional<StreamingChatModel> streamingChatModel();

    String modelName();

    default Optional<ChatModel> chatModelFor(UUID projectId, UUID userId, UUID sessionId, String agentNode) {
        return chatModel();
    }

    default Optional<StreamingChatModel> streamingChatModelFor(UUID projectId, UUID userId, UUID sessionId, String agentNode) {
        return streamingChatModel();
    }

    default RoutingMetadata lastRoutingMetadata() {
        return RoutingMetadata.NONE;
    }
}
