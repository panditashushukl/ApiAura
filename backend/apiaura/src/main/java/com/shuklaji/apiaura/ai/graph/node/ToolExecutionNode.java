package com.shuklaji.apiaura.ai.graph.node;

import com.shuklaji.apiaura.ai.entity.AiAction;
import com.shuklaji.apiaura.ai.enums.AiActionRisk;
import com.shuklaji.apiaura.ai.enums.AiActionStatus;
import com.shuklaji.apiaura.ai.enums.AiSessionStatus;
import com.shuklaji.apiaura.ai.graph.AuraAgentState;
import com.shuklaji.apiaura.ai.repository.AiActionRepository;
import com.shuklaji.apiaura.ai.repository.AiChatSessionRepository;
import com.shuklaji.apiaura.ai.tools.AiToolArgumentSupport;
import com.shuklaji.apiaura.ai.tools.AiToolExecutionOutcome;
import com.shuklaji.apiaura.ai.tools.AiToolRegistry;
import com.shuklaji.apiaura.audit.service.AuditEventPublisher;
import com.shuklaji.apiaura.audit.util.AuditDiffUtil;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import lombok.RequiredArgsConstructor;
import org.bsc.langgraph4j.action.NodeAction;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Executes LOW-risk and human-CONFIRMED actions via domain services inside isolated transactions,
 * feeds REJECTED/FAILED results back to the LLM conversation, and publishes audit logs.
 */
@Component
@RequiredArgsConstructor
public class ToolExecutionNode implements NodeAction<AuraAgentState> {

    private final AiActionRepository actionRepository;
    private final AiChatSessionRepository sessionRepository;
    private final AiToolRegistry toolRegistry;
    private final AiToolArgumentSupport argSupport;
    private final AuditEventPublisher auditPublisher;
    private final PlatformTransactionManager transactionManager;

    @Override
    public Map<String, Object> apply(AuraAgentState state) {
        UUID projectId = UUID.fromString(state.projectId());
        UUID userId = UUID.fromString(state.userId());
        UUID sessionId = UUID.fromString(state.sessionId());

        TransactionTemplate txTemplate = new TransactionTemplate(transactionManager);
        txTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        List<ChatMessage> toolResultMessages = new ArrayList<>();
        for (String rawActionId : state.pendingActionIds()) {
            UUID actionId = UUID.fromString(rawActionId);

            AiAction snapshot = txTemplate.execute(status -> actionRepository.findWithDetailsById(actionId)
                    .orElseThrow(() -> new IllegalStateException("AiAction not found: " + actionId)));

            String toolCallId = snapshot.getToolCallId() != null ? snapshot.getToolCallId() : actionId.toString();
            String toolName = snapshot.getToolName();

            if (snapshot.getStatus() == AiActionStatus.FAILED) {
                toolResultMessages.add(ToolExecutionResultMessage.from(
                        toolCallId,
                        toolName,
                        argSupport.toJson(Map.of(
                                "error", snapshot.getErrorMessage() != null ? snapshot.getErrorMessage() : "Action failed"
                        ))
                ));
                continue;
            }

            if (snapshot.getStatus() == AiActionStatus.REJECTED) {
                toolResultMessages.add(ToolExecutionResultMessage.from(
                        toolCallId,
                        toolName,
                        argSupport.toJson(Map.of(
                                "rejected", true,
                                "message", snapshot.getErrorMessage() != null ? snapshot.getErrorMessage() : "User declined this action."
                        ))
                ));
                continue;
            }

            if (snapshot.getStatus() != AiActionStatus.RUNNING && snapshot.getStatus() != AiActionStatus.CONFIRMED) {
                toolResultMessages.add(ToolExecutionResultMessage.from(
                        toolCallId,
                        toolName,
                        argSupport.toJson(Map.of("error", "Unexpected action status before execution: " + snapshot.getStatus()))
                ));
                continue;
            }

            Map<String, Object> effectiveArgs = mergeUserEdits(state, snapshot);
            UUID orgId = snapshot.getProject().getOrganization() != null
                    ? snapshot.getProject().getOrganization().getId()
                    : null;

            try {
                AiToolExecutionOutcome outcome = txTemplate.execute(txStatus -> {
                    AiAction managed = actionRepository.findById(actionId)
                            .orElseThrow(() -> new IllegalStateException("AiAction not found: " + actionId));
                    managed.setStatus(AiActionStatus.RUNNING);
                    actionRepository.saveAndFlush(managed);

                    AiToolExecutionOutcome result = toolRegistry.execute(toolName, projectId, userId, effectiveArgs);

                    managed.setStatus(AiActionStatus.SUCCESS);
                    managed.setResourceType(result.resourceType());
                    managed.setResourceId(result.resourceId());
                    managed.setResult(result.resultData());
                    managed.setExecutedAt(Instant.now());
                    actionRepository.saveAndFlush(managed);

                    if (managed.getRiskLevel() != AiActionRisk.LOW) {
                        Map<String, Object> auditState = new LinkedHashMap<>();
                        auditState.put("toolName", toolName);
                        auditState.put("riskLevel", managed.getRiskLevel().name());
                        auditState.put("payload", AuditDiffUtil.redact(effectiveArgs));
                        auditState.put("resourceType", result.resourceType());
                        auditState.put("resourceId", result.resourceId() != null ? result.resourceId().toString() : null);

                        auditPublisher.publishChange(
                                orgId,
                                projectId,
                                AuditEntityType.AI_ACTION,
                                managed.getId(),
                                "AI: " + toolName,
                                AuditAction.EXECUTED,
                                userId,
                                null,
                                auditState
                        );
                    }
                    return result;
                });

                toolResultMessages.add(ToolExecutionResultMessage.from(toolCallId, toolName, outcome.summaryText()));
            } catch (Exception ex) {
                String err = ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName();
                txTemplate.executeWithoutResult(txStatus -> {
                    AiAction failed = actionRepository.findById(actionId).orElse(null);
                    if (failed != null) {
                        failed.setStatus(AiActionStatus.FAILED);
                        failed.setErrorMessage(err);
                        failed.setExecutedAt(Instant.now());
                        actionRepository.saveAndFlush(failed);
                    }
                });

                toolResultMessages.add(ToolExecutionResultMessage.from(
                        toolCallId,
                        toolName,
                        argSupport.toJson(Map.of("error", err))
                ));
            }
        }

        txTemplate.executeWithoutResult(txStatus ->
                sessionRepository.findById(sessionId).ifPresent(session -> {
                    if (session.getStatus() == AiSessionStatus.PAUSED_FOR_APPROVAL) {
                        session.setStatus(AiSessionStatus.ACTIVE);
                        sessionRepository.saveAndFlush(session);
                    }
                })
        );

        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put(AuraAgentState.MESSAGES, toolResultMessages);
        updates.put(AuraAgentState.PENDING_ACTION_IDS, List.of());
        updates.put(AuraAgentState.APPROVAL_DECISIONS, Map.of());
        updates.put(AuraAgentState.GATE_DECISION, "");
        return updates;
    }

    private Map<String, Object> mergeUserEdits(AuraAgentState state, AiAction action) {
        Map<String, Object> base = action.getActionPayload() != null
                ? new LinkedHashMap<>(action.getActionPayload())
                : new LinkedHashMap<>();
        Map<String, Object> decision = state.approvalDecisions().get(action.getId().toString());
        if (decision != null && decision.get("editedPayload") instanceof Map<?, ?> edits) {
            edits.forEach((k, v) -> {
                if (k != null) {
                    base.put(String.valueOf(k), v);
                }
            });
        }
        return base;
    }
}
