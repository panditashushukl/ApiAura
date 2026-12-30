package com.shuklaji.apiaura.ai.provider;

import com.shuklaji.apiaura.ai.config.AuraModelProvider;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Primary {@link AuraModelProvider} bridging LangGraph4j's {@code PlannerAgentNode} to the
 * Dual-Provider (Groq + Google Gemini) Free-Tier-First router, circuit breaker, quota tracker,
 * and automatic fallback engine.
 */
@Component
@RequiredArgsConstructor
public class RoutingAuraModelProvider implements AuraModelProvider {

    private final ModelRegistry modelRegistry;
    private final TaskCapabilityClassifier capabilityClassifier;
    private final RetryAndFallbackService retryAndFallbackService;

    private volatile RoutingMetadata lastRouting = RoutingMetadata.NONE;

    @Override
    public Optional<ChatModel> chatModel() {
        boolean anyConfigured = modelRegistry.allModels().stream()
                .anyMatch(m -> m.enabled() && (!modelRegistry.isFreeTierOnly() || m.freeTier()));
        if (!anyConfigured) {
            return Optional.empty();
        }
        return Optional.of(new RoutedChatModel(null, null, null, null, "planner_agent"));
    }

    @Override
    public Optional<StreamingChatModel> streamingChatModel() {
        boolean anyConfigured = modelRegistry.allModels().stream()
                .anyMatch(m -> m.enabled() && m.streaming() && (!modelRegistry.isFreeTierOnly() || m.freeTier()));
        if (!anyConfigured) {
            return Optional.empty();
        }
        return Optional.of(new RoutedStreamingChatModel(null, null, null, null, "planner_agent"));
    }

    @Override
    public Optional<ChatModel> chatModelFor(UUID projectId, UUID userId, UUID sessionId, String agentNode) {
        boolean anyConfigured = modelRegistry.allModels().stream()
                .anyMatch(m -> m.enabled() && (!modelRegistry.isFreeTierOnly() || m.freeTier()));
        if (!anyConfigured) {
            return Optional.empty();
        }
        return Optional.of(new RoutedChatModel(null, projectId, userId, sessionId, agentNode));
    }

    @Override
    public Optional<StreamingChatModel> streamingChatModelFor(UUID projectId, UUID userId, UUID sessionId, String agentNode) {
        boolean anyConfigured = modelRegistry.allModels().stream()
                .anyMatch(m -> m.enabled() && m.streaming() && (!modelRegistry.isFreeTierOnly() || m.freeTier()));
        if (!anyConfigured) {
            return Optional.empty();
        }
        return Optional.of(new RoutedStreamingChatModel(null, projectId, userId, sessionId, agentNode));
    }

    @Override
    public String modelName() {
        if (lastRouting != null && lastRouting.qualifiedModelName() != null && !lastRouting.qualifiedModelName().isBlank()) {
            return lastRouting.qualifiedModelName();
        }
        return modelRegistry.allModels().stream()
                .filter(ModelDescriptor::enabled)
                .map(ModelDescriptor::qualifiedName)
                .findFirst()
                .orElse("unconfigured");
    }

    @Override
    public RoutingMetadata lastRoutingMetadata() {
        return lastRouting != null ? lastRouting : RoutingMetadata.NONE;
    }

    private final class RoutedChatModel implements ChatModel {
        private final UUID orgId;
        private final UUID projectId;
        private final UUID userId;
        private final UUID sessionId;
        private final String agentNode;

        private RoutedChatModel(UUID orgId, UUID projectId, UUID userId, UUID sessionId, String agentNode) {
            this.orgId = orgId;
            this.projectId = projectId;
            this.userId = userId;
            this.sessionId = sessionId;
            this.agentNode = agentNode;
        }

        @Override
        public ChatResponse doChat(ChatRequest request) {
            boolean hasTools = request.toolSpecifications() != null && !request.toolSpecifications().isEmpty();
            TaskCapabilityClassifier.ClassificationResult cls = capabilityClassifier.classify(request.messages(), hasTools);
            RetryAndFallbackService.ExecutionContext ctx = new RetryAndFallbackService.ExecutionContext(
                    orgId, projectId, userId, sessionId, agentNode,
                    cls.capability(), cls.estimatedInputTokens(), hasTools, false
            );
            RetryAndFallbackService.ExecutionResult result = retryAndFallbackService.executeSync(request, ctx);
            lastRouting = new RoutingMetadata(
                    result.provider().name(),
                    result.modelId(),
                    result.qualifiedModelName(),
                    result.capability().name(),
                    result.routingReason(),
                    result.fallbackUsed(),
                    result.cacheHit()
            );
            return result.response();
        }
    }

    private final class RoutedStreamingChatModel implements StreamingChatModel {
        private final UUID orgId;
        private final UUID projectId;
        private final UUID userId;
        private final UUID sessionId;
        private final String agentNode;

        private RoutedStreamingChatModel(UUID orgId, UUID projectId, UUID userId, UUID sessionId, String agentNode) {
            this.orgId = orgId;
            this.projectId = projectId;
            this.userId = userId;
            this.sessionId = sessionId;
            this.agentNode = agentNode;
        }

        @Override
        public void doChat(ChatRequest request, StreamingChatResponseHandler handler) {
            boolean hasTools = request.toolSpecifications() != null && !request.toolSpecifications().isEmpty();
            TaskCapabilityClassifier.ClassificationResult cls = capabilityClassifier.classify(request.messages(), hasTools);
            RetryAndFallbackService.ExecutionContext ctx = new RetryAndFallbackService.ExecutionContext(
                    orgId, projectId, userId, sessionId, agentNode,
                    cls.capability(), cls.estimatedInputTokens(), hasTools, false
            );
            retryAndFallbackService.executeStream(request, ctx, handler, meta ->
                    lastRouting = new RoutingMetadata(
                            meta.provider().name(),
                            meta.modelId(),
                            meta.qualifiedModelName(),
                            meta.capability().name(),
                            meta.routingReason(),
                            meta.fallbackUsed(),
                            false
                    )
            );
        }
    }
}
