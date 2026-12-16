package com.shuklaji.apiaura.ai.policy;

import com.shuklaji.apiaura.ai.enums.AiActionRisk;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * Enforces project-scoped membership/editor policies for AI tool proposals and confirmations.
 */
@Service
@RequiredArgsConstructor
public class AiPermissionService {

    private final ProjectAccessHelper projectAccessHelper;
    private final AiRiskClassifier riskClassifier;

    public void assertCanExecuteTool(UUID projectId, UUID userId, String toolName) {
        if (!riskClassifier.isKnownTool(toolName)) {
            throw new IllegalArgumentException("Unsupported or restricted AI tool: " + toolName);
        }
        AiActionRisk risk = riskClassifier.classify(toolName);
        if (risk == AiActionRisk.MEDIUM || risk == AiActionRisk.CRITICAL) {
            projectAccessHelper.requireEditor(projectId, userId);
        } else {
            projectAccessHelper.requireMember(projectId, userId);
        }
    }

    public boolean canExecuteTool(UUID projectId, UUID userId, String toolName) {
        try {
            assertCanExecuteTool(projectId, userId, toolName);
            return true;
        } catch (RuntimeException ex) {
            return false;
        }
    }
}
