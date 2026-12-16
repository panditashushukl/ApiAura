package com.shuklaji.apiaura.ai.tools;

import com.shuklaji.apiaura.ai.enums.AiActionRisk;
import com.shuklaji.apiaura.ai.policy.AiPermissionService;
import com.shuklaji.apiaura.ai.policy.AiRiskClassifier;
import dev.langchain4j.agent.tool.ToolSpecification;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Unified registry exposing ApiAura tool specifications to Gemini and enforcing RBAC + risk policies on execution.
 */
@Component
@RequiredArgsConstructor
public class AiToolRegistry {

    private final ProjectInspectTools inspectTools;
    private final AuthoringTools authoringTools;
    private final ExecutionTools executionTools;
    private final AiRiskClassifier riskClassifier;
    private final AiPermissionService permissionService;
    private final AiToolArgumentSupport argSupport;

    public List<ToolSpecification> toolSpecifications() {
        List<ToolSpecification> specs = new ArrayList<>();
        specs.addAll(inspectTools.toolSpecifications());
        specs.addAll(authoringTools.toolSpecifications());
        specs.addAll(executionTools.toolSpecifications());
        return specs;
    }

    public AiToolExecutionOutcome execute(String toolName, UUID projectId, UUID userId, Map<String, Object> args) {
        permissionService.assertCanExecuteTool(projectId, userId, toolName);
        AiActionRisk risk = riskClassifier.classify(toolName);
        AiToolExecutionOutcome raw = switch (risk) {
            case LOW -> inspectTools.execute(toolName, projectId, userId, args);
            case MEDIUM -> authoringTools.execute(toolName, projectId, userId, args);
            case HIGH -> executionTools.execute(toolName, projectId, userId, args);
            case CRITICAL -> throw new IllegalArgumentException("Critical or unknown tool blocked: " + toolName);
        };
        return new AiToolExecutionOutcome(
                raw.resourceType(),
                raw.resourceId(),
                argSupport.toJsonSafeMap(raw.resultData()),
                raw.summaryText()
        );
    }
}
