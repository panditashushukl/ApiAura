package com.shuklaji.apiaura.ai.service;

import com.shuklaji.apiaura.ai.config.AuraModelProvider;
import com.shuklaji.apiaura.ai.dto.request.ConfirmAiActionRequest;
import com.shuklaji.apiaura.ai.dto.request.SendAiMessageRequest;
import com.shuklaji.apiaura.ai.dto.response.AiActionResponse;
import com.shuklaji.apiaura.ai.dto.response.AiChatTurnResponse;
import com.shuklaji.apiaura.ai.dto.response.AiMessageResponse;
import com.shuklaji.apiaura.ai.dto.response.AiStreamEvent;
import com.shuklaji.apiaura.ai.entity.AiAction;
import com.shuklaji.apiaura.ai.entity.AiChatSession;
import com.shuklaji.apiaura.ai.entity.AiMessage;
import com.shuklaji.apiaura.ai.enums.AiActionStatus;
import com.shuklaji.apiaura.ai.enums.AiMessageRole;
import com.shuklaji.apiaura.ai.enums.AiSessionStatus;
import com.shuklaji.apiaura.ai.graph.AuraAgentState;
import com.shuklaji.apiaura.ai.graph.AuraGraphFactory;
import com.shuklaji.apiaura.ai.graph.node.PlannerAgentNode;
import com.shuklaji.apiaura.ai.policy.AiPermissionService;
import com.shuklaji.apiaura.ai.repository.AiActionRepository;
import com.shuklaji.apiaura.ai.repository.AiChatSessionRepository;
import com.shuklaji.apiaura.ai.repository.AiMessageRepository;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import dev.langchain4j.data.message.UserMessage;
import lombok.extern.slf4j.Slf4j;
import org.bsc.async.AsyncGenerator;
import org.bsc.langgraph4j.CompiledGraph;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.GraphResult;
import org.bsc.langgraph4j.NodeOutput;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.action.InterruptionMetadata;
import org.bsc.langgraph4j.streaming.StreamingOutput;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Coordinates LangGraph4j graph runs, SSE token streaming, checkpoint persistence,
 * and Human-in-the-Loop action confirmation / rejection resumption.
 */
@Slf4j
@Service
public class AiOrchestrationService {

    private static final long SSE_TIMEOUT_MS = 120_000L;
    private static final String DEFAULT_SESSION_TITLE = "AI Assistant Session";

    private final AiSessionServiceImpl sessionService;
    private final AiChatSessionRepository sessionRepository;
    private final AiMessageRepository messageRepository;
    private final AiActionRepository actionRepository;
    private final AiPermissionService permissionService;
    private final ProjectAccessHelper projectAccessHelper;
    private final AuraGraphFactory graphFactory;
    private final AuraModelProvider modelProvider;
    private final ExecutorService aiStreamExecutor;
    private final TransactionTemplate txTemplate;

    public AiOrchestrationService(
            AiSessionServiceImpl sessionService,
            AiChatSessionRepository sessionRepository,
            AiMessageRepository messageRepository,
            AiActionRepository actionRepository,
            AiPermissionService permissionService,
            ProjectAccessHelper projectAccessHelper,
            AuraGraphFactory graphFactory,
            AuraModelProvider modelProvider,
            @Qualifier("aiStreamExecutor") ExecutorService aiStreamExecutor,
            PlatformTransactionManager transactionManager
    ) {
        this.sessionService = sessionService;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.actionRepository = actionRepository;
        this.permissionService = permissionService;
        this.projectAccessHelper = projectAccessHelper;
        this.graphFactory = graphFactory;
        this.modelProvider = modelProvider;
        this.aiStreamExecutor = aiStreamExecutor;
        this.txTemplate = new TransactionTemplate(transactionManager);
    }

    public AiChatTurnResponse sendMessage(UUID sessionId, UUID userId, SendAiMessageRequest request) {
        PreparedTurn prepared = txTemplate.execute(status -> prepareUserTurn(sessionId, userId, request));
        return executeGraphTurn(
                prepared.sessionId(),
                prepared.threadId(),
                prepared.userMessageDto(),
                GraphInput.args(prepared.graphInput()),
                buildRunnableConfig(prepared.threadId(), false),
                event -> {}
        );
    }

    public SseEmitter streamMessage(UUID sessionId, UUID userId, SendAiMessageRequest request) {
        PreparedTurn prepared = txTemplate.execute(status -> prepareUserTurn(sessionId, userId, request));
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        java.util.concurrent.atomic.AtomicBoolean emitterClosed = new java.util.concurrent.atomic.AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicReference<org.bsc.async.AsyncGenerator.Cancellable<NodeOutput<AuraAgentState>>> activeStreamRef =
                new java.util.concurrent.atomic.AtomicReference<>();

        emitter.onCompletion(() -> {
            emitterClosed.set(true);
            cancelStreamQuietly(activeStreamRef.getAndSet(null));
        });
        emitter.onTimeout(() -> {
            if (emitterClosed.compareAndSet(false, true)) {
                cancelStreamQuietly(activeStreamRef.getAndSet(null));
                completeEmitterQuietly(emitter);
            }
        });
        emitter.onError(err -> {
            emitterClosed.set(true);
            cancelStreamQuietly(activeStreamRef.getAndSet(null));
            log.debug("SSE transport error for session {}: {}",
                    sessionId, err != null ? err.getMessage() : "unknown");
        });

        aiStreamExecutor.submit(() -> {
            try {
                executeGraphTurn(
                        prepared.sessionId(),
                        prepared.threadId(),
                        prepared.userMessageDto(),
                        GraphInput.args(prepared.graphInput()),
                        buildRunnableConfig(prepared.threadId(), true),
                        event -> sendSseEvent(emitter, emitterClosed, event),
                        activeStreamRef
                );
                if (emitterClosed.compareAndSet(false, true)) {
                    completeEmitterQuietly(emitter);
                }
            } catch (Exception ex) {
                String readableError = extractReadableErrorMessage(ex);
                log.warn("AI SSE stream error for session {}: {}", sessionId, readableError, ex);
                if (!emitterClosed.get()) {
                    sendSseEvent(emitter, emitterClosed, AiStreamEvent.builder()
                            .type("ERROR")
                            .error(readableError)
                            .build());
                }
                if (emitterClosed.compareAndSet(false, true)) {
                    completeEmitterQuietly(emitter);
                }
            }
        });

        return emitter;
    }

    public AiChatTurnResponse confirmAction(UUID actionId, UUID userId, ConfirmAiActionRequest request) {
        return decideAndMaybeResume(actionId, userId, true, request);
    }

    public AiChatTurnResponse rejectAction(UUID actionId, UUID userId, ConfirmAiActionRequest request) {
        return decideAndMaybeResume(actionId, userId, false, request);
    }

    private PreparedTurn prepareUserTurn(UUID sessionId, UUID userId, SendAiMessageRequest request) {
        AiChatSession session = sessionService.requireOwnedSession(sessionId, userId);

        List<AiAction> pending = actionRepository.findAllBySessionIdAndStatusOrderByCreatedAtAsc(
                sessionId, AiActionStatus.PENDING
        );
        if (!pending.isEmpty()) {
            throw new BadRequestException(
                    "Session has pending actions awaiting approval. Confirm or reject them before sending a new message."
            );
        }

        String prompt = request.getMessage().trim();
        if (DEFAULT_SESSION_TITLE.equals(session.getTitle())) {
            String autoTitle = prompt.length() > 80 ? prompt.substring(0, 80) + "..." : prompt;
            session.setTitle(autoTitle);
            session = sessionRepository.saveAndFlush(session);
        }

        AiMessage userMsg = new AiMessage();
        userMsg.setSession(session);
        userMsg.setRole(AiMessageRole.USER);
        userMsg.setContent(prompt);
        userMsg.setTraceId(MDC.get("traceId"));
        AiMessage savedUserMsg = messageRepository.saveAndFlush(userMsg);

        UUID effectiveEnvId = request.getEnvironmentId() != null
                ? request.getEnvironmentId()
                : (session.getEnvironment() != null ? session.getEnvironment().getId() : null);

        Map<String, Object> inputMap = new LinkedHashMap<>();
        inputMap.put(AuraAgentState.MESSAGES, List.of(UserMessage.from(prompt)));
        inputMap.put(AuraAgentState.PROJECT_ID, session.getProject().getId().toString());
        inputMap.put(AuraAgentState.USER_ID, userId.toString());
        inputMap.put(AuraAgentState.SESSION_ID, session.getId().toString());
        inputMap.put(AuraAgentState.ENVIRONMENT_ID, effectiveEnvId != null ? effectiveEnvId.toString() : "");
        inputMap.put(AuraAgentState.FOCUS_API_ID, request.getFocusApiId() != null ? request.getFocusApiId().toString() : "");
        inputMap.put(AuraAgentState.LAST_EXECUTION_SUMMARY, request.getLastExecutionSummary() != null ? request.getLastExecutionSummary() : "");

        return new PreparedTurn(
                session.getId(),
                session.getThreadId(),
                AiSessionServiceImpl.toMessageResponse(savedUserMsg),
                inputMap
        );
    }

    private AiChatTurnResponse decideAndMaybeResume(
            UUID actionId,
            UUID userId,
            boolean approved,
            ConfirmAiActionRequest request
    ) {
        DecisionSnapshot decision = txTemplate.execute(status -> recordActionDecision(actionId, userId, approved, request));

        if (!decision.remainingPending().isEmpty()) {
            return AiChatTurnResponse.builder()
                    .sessionStatus(AiSessionStatus.PAUSED_FOR_APPROVAL)
                    .actions(decision.remainingPending())
                    .awaitingConfirmation(true)
                    .interruptionNode(AuraGraphFactory.NODE_AWAIT_APPROVAL)
                    .build();
        }

        Map<String, Object> resumeUpdates = new LinkedHashMap<>();
        resumeUpdates.put(AuraAgentState.APPROVAL_DECISIONS, decision.decisionsByActionId());

        return executeGraphTurn(
                decision.sessionId(),
                decision.threadId(),
                null,
                GraphInput.resume(resumeUpdates),
                buildRunnableConfig(decision.threadId(), false),
                event -> {}
        );
    }

    private DecisionSnapshot recordActionDecision(
            UUID actionId,
            UUID userId,
            boolean approved,
            ConfirmAiActionRequest request
    ) {
        AiAction action = actionRepository.findWithDetailsById(actionId)
                .orElseThrow(() -> new ResourceNotFoundException("AI action not found"));

        AiChatSession session = action.getSession();
        if (!session.getUser().getId().equals(userId)) {
            throw new ResourceNotFoundException("AI action not found");
        }
        projectAccessHelper.requireMember(session.getProject().getId(), userId);

        if (action.getStatus() != AiActionStatus.PENDING) {
            throw new BadRequestException("Action has already been resolved with status: " + action.getStatus());
        }

        if (approved) {
            permissionService.assertCanExecuteTool(session.getProject().getId(), userId, action.getToolName());
            if (request != null && request.getEditedPayload() != null && !request.getEditedPayload().isEmpty()) {
                Map<String, Object> merged = new LinkedHashMap<>(
                        action.getActionPayload() != null ? action.getActionPayload() : Map.of()
                );
                merged.putAll(request.getEditedPayload());
                action.setActionPayload(merged);
            }
            action.setStatus(AiActionStatus.CONFIRMED);
            action.setConfirmed(true);
        } else {
            action.setStatus(AiActionStatus.REJECTED);
            action.setConfirmed(false);
            if (request != null && request.getReason() != null && !request.getReason().isBlank()) {
                action.setErrorMessage(request.getReason().trim());
            } else {
                action.setErrorMessage("Rejected by user");
            }
        }

        action.setConfirmedBy(userId);
        action.setConfirmedAt(Instant.now());
        actionRepository.saveAndFlush(action);

        List<AiActionResponse> remainingPending = actionRepository
                .findAllBySessionIdAndStatusOrderByCreatedAtAsc(session.getId(), AiActionStatus.PENDING)
                .stream()
                .map(AiSessionServiceImpl::toActionResponse)
                .toList();

        Map<String, Map<String, Object>> decisionMap = new LinkedHashMap<>();
        for (AiAction a : actionRepository.findAllBySessionIdOrderByCreatedAtDesc(session.getId())) {
            if (a.getStatus() == AiActionStatus.CONFIRMED || a.getStatus() == AiActionStatus.REJECTED) {
                Map<String, Object> entry = new LinkedHashMap<>();
                entry.put("approved", a.getStatus() == AiActionStatus.CONFIRMED);
                if (a.getActionPayload() != null) {
                    entry.put("editedPayload", a.getActionPayload());
                }
                decisionMap.put(a.getId().toString(), entry);
            }
        }

        return new DecisionSnapshot(session.getId(), session.getThreadId(), remainingPending, decisionMap);
    }

    private AiChatTurnResponse executeGraphTurn(
            UUID sessionId,
            String threadId,
            AiMessageResponse userMessageDto,
            GraphInput graphInput,
            RunnableConfig config,
            Consumer<AiStreamEvent> eventSink
    ) {
        return executeGraphTurn(sessionId, threadId, userMessageDto, graphInput, config, eventSink, null);
    }

    private AiChatTurnResponse executeGraphTurn(
            UUID sessionId,
            String threadId,
            AiMessageResponse userMessageDto,
            GraphInput graphInput,
            RunnableConfig config,
            Consumer<AiStreamEvent> eventSink,
            java.util.concurrent.atomic.AtomicReference<org.bsc.async.AsyncGenerator.Cancellable<NodeOutput<AuraAgentState>>> activeStreamRef
    ) {
        CompiledGraph<AuraAgentState> graph = graphFactory.getCompiledGraph();
        org.bsc.async.AsyncGenerator.Cancellable<NodeOutput<AuraAgentState>> stream = graph.stream(graphInput, config);
        if (activeStreamRef != null) {
            activeStreamRef.set(stream);
        }
        try {
            return consumeGraphStream(sessionId, userMessageDto, stream, eventSink);
        } finally {
            if (activeStreamRef != null) {
                activeStreamRef.compareAndSet(stream, null);
            }
        }
    }

    private AiChatTurnResponse consumeGraphStream(
            UUID sessionId,
            AiMessageResponse userMessageDto,
            AsyncGenerator<NodeOutput<AuraAgentState>> stream,
            Consumer<AiStreamEvent> eventSink
    ) {

        Instant turnStartedAt = Instant.now().minusMillis(50);
        AuraAgentState lastState = null;

        for (NodeOutput<AuraAgentState> output : stream) {
            if (output instanceof StreamingOutput<AuraAgentState> streamingOut) {
                String chunk = streamingOut.chunk();
                if (chunk != null && !chunk.isEmpty()) {
                    eventSink.accept(AiStreamEvent.builder()
                            .type("TOKEN")
                            .node(streamingOut.node())
                            .token(chunk)
                            .build());
                }
                if (streamingOut.state() != null) {
                    lastState = streamingOut.state();
                }
            } else {
                lastState = output.state();
                AuraModelProvider.RoutingMetadata meta = modelProvider.lastRoutingMetadata();
                eventSink.accept(AiStreamEvent.builder()
                        .type("NODE_STATUS")
                        .node(output.node())
                        .provider(meta != null ? meta.provider() : null)
                        .model(meta != null && meta.modelId() != null ? meta.modelId() : null)
                        .capability(meta != null ? meta.capability() : null)
                        .fallbackUsed(meta != null ? meta.fallbackUsed() : null)
                        .build());

                if (AuraGraphFactory.NODE_EXEC_LOW_TOOLS.equals(output.node())
                        || AuraGraphFactory.NODE_EXEC_APPROVED_TOOLS.equals(output.node())) {
                    List<AiActionResponse> completed = txTemplate.execute(status ->
                            actionRepository.findAllBySessionIdOrderByCreatedAtDesc(sessionId)
                                    .stream()
                                    .filter(a -> a.getExecutedAt() != null && !a.getExecutedAt().isBefore(turnStartedAt))
                                    .map(AiSessionServiceImpl::toActionResponse)
                                    .toList()
                    );
                    if (completed != null) {
                        for (AiActionResponse c : completed) {
                            eventSink.accept(AiStreamEvent.builder()
                                    .type("TOOL_RESULT")
                                    .node(output.node())
                                    .action(c)
                                    .build());
                        }
                    }
                }
            }
        }

        GraphResult result = GraphResult.from(stream);
        if (result.isInterruptionMetadata()) {
            InterruptionMetadata<AuraAgentState> interruption = result.asInterruptionMetadata();
            int tokenUsage = lastState != null ? lastState.tokenUsage() : 0;

            AiChatTurnResponse paused = txTemplate.execute(status ->
                    persistPausedTurn(sessionId, userMessageDto, interruption.nodeId(), tokenUsage)
            );

            eventSink.accept(AiStreamEvent.builder()
                    .type("ACTION_REQUIRED")
                    .node(interruption.nodeId())
                    .message(paused.getAssistantMessage())
                    .actions(paused.getActions())
                    .sessionStatus(AiSessionStatus.PAUSED_FOR_APPROVAL)
                    .build());

            return paused;
        }

        String finalText = lastState != null && lastState.finalResponse() != null && !lastState.finalResponse().isBlank()
                ? lastState.finalResponse()
                : "Completed.";
        String modelName = lastState != null && !lastState.modelName().isBlank()
                ? lastState.modelName()
                : modelProvider.modelName();
        int tokens = lastState != null ? lastState.tokenUsage() : 0;

        AiChatTurnResponse completed = txTemplate.execute(status ->
                persistCompletedTurn(sessionId, userMessageDto, finalText, modelName, tokens, turnStartedAt)
        );

        eventSink.accept(AiStreamEvent.builder()
                .type("TURN_COMPLETE")
                .message(completed.getAssistantMessage())
                .actions(completed.getActions())
                .sessionStatus(AiSessionStatus.ACTIVE)
                .build());

        return completed;
    }

    private AiChatTurnResponse persistPausedTurn(
            UUID sessionId,
            AiMessageResponse userMessageDto,
            String interruptionNode,
            int tokenUsage
    ) {
        AiChatSession session = sessionRepository.findWithDetailsById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("AI session not found"));
        List<AiAction> pendingActions = actionRepository.findAllBySessionIdAndStatusOrderByCreatedAtAsc(
                sessionId, AiActionStatus.PENDING
        );
        for (AiAction pending : pendingActions) {
            pending.setCheckpointId(interruptionNode);
        }

        String summary = buildPendingSummary(pendingActions);
        AiMessage assistantMsg = persistAssistantMessage(
                session,
                summary,
                modelProvider.modelName(),
                tokenUsage,
                pendingActions
        );
        for (AiAction pending : pendingActions) {
            pending.setMessage(assistantMsg);
        }
        actionRepository.saveAllAndFlush(pendingActions);

        session.setStatus(AiSessionStatus.PAUSED_FOR_APPROVAL);
        sessionRepository.saveAndFlush(session);

        List<AiActionResponse> actionResponses = pendingActions.stream()
                .map(AiSessionServiceImpl::toActionResponse)
                .toList();

        return AiChatTurnResponse.builder()
                .sessionStatus(AiSessionStatus.PAUSED_FOR_APPROVAL)
                .userMessage(userMessageDto)
                .assistantMessage(AiSessionServiceImpl.toMessageResponse(assistantMsg))
                .actions(actionResponses)
                .awaitingConfirmation(true)
                .interruptionNode(interruptionNode)
                .build();
    }

    private AiChatTurnResponse persistCompletedTurn(
            UUID sessionId,
            AiMessageResponse userMessageDto,
            String finalText,
            String modelName,
            int tokens,
            Instant turnStartedAt
    ) {
        AiChatSession session = sessionRepository.findWithDetailsById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("AI session not found"));

        List<AiAction> recentActions = actionRepository.findAllBySessionIdOrderByCreatedAtDesc(sessionId)
                .stream()
                .filter(a -> a.getCreatedAt() != null && !a.getCreatedAt().isBefore(turnStartedAt))
                .toList();

        AiMessage assistantMsg = persistAssistantMessage(session, finalText, modelName, tokens, recentActions);
        for (AiAction a : recentActions) {
            if (a.getMessage() == null) {
                a.setMessage(assistantMsg);
            }
        }
        if (!recentActions.isEmpty()) {
            actionRepository.saveAllAndFlush(recentActions);
        }

        session.setStatus(AiSessionStatus.ACTIVE);
        sessionRepository.saveAndFlush(session);

        return AiChatTurnResponse.builder()
                .sessionStatus(AiSessionStatus.ACTIVE)
                .userMessage(userMessageDto)
                .assistantMessage(AiSessionServiceImpl.toMessageResponse(assistantMsg))
                .actions(recentActions.stream().map(AiSessionServiceImpl::toActionResponse).toList())
                .awaitingConfirmation(false)
                .build();
    }

    private AiMessage persistAssistantMessage(
            AiChatSession session,
            String content,
            String modelName,
            int tokenCount,
            List<AiAction> actions
    ) {
        AiMessage msg = new AiMessage();
        msg.setSession(session);
        msg.setRole(AiMessageRole.ASSISTANT);
        msg.setContent(content);
        msg.setModel(modelName);
        msg.setTokenCount(tokenCount > 0 ? tokenCount : null);
        msg.setTraceId(MDC.get("traceId"));
        if (actions != null && !actions.isEmpty()) {
            List<Map<String, Object>> toolCallMeta = actions.stream().map(a -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("actionId", a.getId().toString());
                m.put("toolName", a.getToolName());
                m.put("riskLevel", a.getRiskLevel().name());
                m.put("status", a.getStatus().name());
                return m;
            }).toList();
            msg.setToolCalls(toolCallMeta);
        }
        return messageRepository.saveAndFlush(msg);
    }

    private String buildPendingSummary(List<AiAction> pendingActions) {
        String toolList = pendingActions.stream()
                .map(a -> "`" + a.getToolName() + "` (" + a.getRiskLevel() + " risk)")
                .collect(Collectors.joining(", "));
        return "Action confirmation required before proceeding: " + toolList + ". Review the proposed parameters below to confirm or reject.";
    }

    private RunnableConfig buildRunnableConfig(String threadId, boolean streamTokens) {
        return RunnableConfig.builder()
                .threadId(threadId)
                .addMetadata(PlannerAgentNode.STREAM_TOKENS_METADATA, streamTokens)
                .build();
    }

    private void sendSseEvent(
            SseEmitter emitter,
            java.util.concurrent.atomic.AtomicBoolean emitterClosed,
            AiStreamEvent event
    ) {
        if (emitterClosed != null && emitterClosed.get()) {
            return;
        }
        try {
            emitter.send(SseEmitter.event()
                    .name(event.getType() != null ? event.getType().toLowerCase() : "message")
                    .data(event, org.springframework.http.MediaType.APPLICATION_JSON));
        } catch (IOException | IllegalStateException ex) {
            if (emitterClosed != null) {
                emitterClosed.set(true);
            }
            log.debug("SSE client disconnected or emitter closed: {}", ex.getMessage());
        }
    }

    private void completeEmitterQuietly(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (Exception ex) {
            log.debug("Ignoring SSE emitter completion cleanup failure: {}", ex.getMessage());
        }
    }

    private void cancelStreamQuietly(org.bsc.async.AsyncGenerator.Cancellable<NodeOutput<AuraAgentState>> stream) {
        if (stream == null) {
            return;
        }
        try {
            if (!stream.isCancelled()) {
                stream.cancel(true);
            }
        } catch (Exception ex) {
            log.debug("Ignoring LangGraph stream cancellation error: {}", ex.getMessage());
        }
    }

    private String extractReadableErrorMessage(Throwable ex) {
        Throwable cursor = ex;
        while (cursor.getCause() != null && cursor.getCause() != cursor && isWrapperException(cursor)) {
            cursor = cursor.getCause();
        }
        String raw = cursor.getMessage();
        if (raw == null || raw.isBlank()) {
            raw = ex.getMessage();
        }
        if (raw == null || raw.isBlank()) {
            return "AI streaming error";
        }
        String trimmed = raw.trim();
        int msgIdx = trimmed.indexOf("\"message\"");
        if (trimmed.startsWith("{") && msgIdx >= 0) {
            int colon = trimmed.indexOf(':', msgIdx);
            int firstQuote = colon >= 0 ? trimmed.indexOf('"', colon + 1) : -1;
            int secondQuote = firstQuote >= 0 ? trimmed.indexOf('"', firstQuote + 1) : -1;
            if (secondQuote > firstQuote) {
                return trimmed.substring(firstQuote + 1, secondQuote);
            }
        }
        return trimmed;
    }

    private boolean isWrapperException(Throwable ex) {
        return ex instanceof java.util.concurrent.CompletionException
                || ex instanceof java.util.concurrent.ExecutionException
                || ex instanceof org.bsc.langgraph4j.GraphRunnerException
                || (ex.getClass() == RuntimeException.class && ex.getCause() != null);
    }

    private record PreparedTurn(
            UUID sessionId,
            String threadId,
            AiMessageResponse userMessageDto,
            Map<String, Object> graphInput
    ) {
    }

    private record DecisionSnapshot(
            UUID sessionId,
            String threadId,
            List<AiActionResponse> remainingPending,
            Map<String, Map<String, Object>> decisionsByActionId
    ) {
    }
}
