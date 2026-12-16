package com.shuklaji.apiaura.ai.graph.node;

import com.shuklaji.apiaura.ai.entity.AiAction;
import com.shuklaji.apiaura.ai.entity.AiChatSession;
import com.shuklaji.apiaura.ai.enums.AiActionRisk;
import com.shuklaji.apiaura.ai.enums.AiActionStatus;
import com.shuklaji.apiaura.ai.enums.AiSessionStatus;
import com.shuklaji.apiaura.ai.graph.AuraAgentState;
import com.shuklaji.apiaura.ai.policy.AiPermissionService;
import com.shuklaji.apiaura.ai.policy.AiRiskClassifier;
import com.shuklaji.apiaura.ai.repository.AiActionRepository;
import com.shuklaji.apiaura.ai.repository.AiChatSessionRepository;
import com.shuklaji.apiaura.ai.tools.AiToolArgumentSupport;
import com.shuklaji.apiaura.audit.util.AuditDiffUtil;
import dev.langchain4j.agent.tool.ToolExecutionRequest;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import lombok.RequiredArgsConstructor;
import org.bsc.langgraph4j.action.NodeAction;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Evaluates proposed tool calls against RBAC/ProjectMember policies and risk tiers,
 * persisting AiAction audit records and deciding whether execution is automatic (LOW)
 * or requires Human-in-the-Loop approval (MEDIUM/HIGH/CRITICAL).
 */
@Component
@RequiredArgsConstructor
public class PolicyRiskGateNode implements NodeAction<AuraAgentState> {

    private final AiRiskClassifier riskClassifier;
    private final AiPermissionService permissionService;
    private final AiToolArgumentSupport argSupport;
    private final AiActionRepository actionRepository;
    private final AiChatSessionRepository sessionRepository;

    @Override
    @Transactional
    public Map<String, Object> apply(AuraAgentState state) {
        List<ChatMessage> messages = state.messages();
        if (messages.isEmpty() || !(messages.get(messages.size() - 1) instanceof AiMessage aiMessage)
                || !aiMessage.hasToolExecutionRequests()) {
            return Map.of(AuraAgentState.GATE_DECISION, "DONE");
        }

        UUID projectId = UUID.fromString(state.projectId());
        UUID userId = UUID.fromString(state.userId());
        UUID sessionId = UUID.fromString(state.sessionId());
        AiChatSession session = sessionRepository.findWithDetailsById(sessionId)
                .orElseThrow(() -> new IllegalStateException("AI session not found: " + sessionId));

        List<String> createdActionIds = new ArrayList<>();
        boolean anyRequiresApproval = false;

        for (ToolExecutionRequest req : aiMessage.toolExecutionRequests()) {
            String toolName = req.name();
            AiActionRisk risk = riskClassifier.classify(toolName);

            Map<String, Object> payload;
            String parseError = null;
            try {
                payload = argSupport.parseArguments(req.arguments());
            } catch (Exception ex) {
                payload = new LinkedHashMap<>();
                parseError = ex.getMessage();
            }

            boolean permitted = parseError == null && permissionService.canExecuteTool(projectId, userId, toolName);
            boolean needsConfirmation = permitted && riskClassifier.requiresConfirmation(risk);

            AiAction action = new AiAction();
            action.setSession(session);
            action.setProject(session.getProject());
            action.setUser(session.getUser());
            action.setToolName(toolName);
            action.setToolCallId(req.id());
            action.setActionPayload(payload);
            action.setRiskLevel(risk);
            action.setConfirmationRequired(needsConfirmation);

            if (parseError != null) {
                action.setStatus(AiActionStatus.FAILED);
                action.setErrorMessage(parseError);
            } else if (!permitted) {
                action.setStatus(AiActionStatus.FAILED);
                action.setErrorMessage("Permission denied: current user lacks required project role for tool '" + toolName + "'");
            } else if (needsConfirmation) {
                action.setStatus(AiActionStatus.PENDING);
                anyRequiresApproval = true;
            } else {
                action.setStatus(AiActionStatus.RUNNING);
            }

            AiAction saved = actionRepository.saveAndFlush(action);
            createdActionIds.add(saved.getId().toString());
        }

        if (anyRequiresApproval) {
            session.setStatus(AiSessionStatus.PAUSED_FOR_APPROVAL);
            sessionRepository.saveAndFlush(session);
        }

        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put(AuraAgentState.PENDING_ACTION_IDS, createdActionIds);
        updates.put(AuraAgentState.GATE_DECISION, anyRequiresApproval ? "AWAIT_APPROVAL" : "LOW_TOOLS");
        return updates;
    }
}
