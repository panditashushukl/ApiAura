package com.shuklaji.apiaura.ai.policy;

import com.shuklaji.apiaura.ai.enums.AiActionRisk;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Classifies AI tool invocations into risk tiers governing automatic execution vs human-in-the-loop confirmation.
 */
@Component
public class AiRiskClassifier {

    private static final Map<String, AiActionRisk> TOOL_RISKS = Map.ofEntries(
            // LOW: Read-only project, endpoint, environment, log, and workflow inspection
            Map.entry("list_project_apis", AiActionRisk.LOW),
            Map.entry("get_api_details", AiActionRisk.LOW),
            Map.entry("list_environments", AiActionRisk.LOW),
            Map.entry("inspect_execution_logs", AiActionRisk.LOW),
            Map.entry("list_workflows", AiActionRisk.LOW),

            // MEDIUM: Authoring or mutating saved workspace definitions
            Map.entry("create_folder", AiActionRisk.MEDIUM),
            Map.entry("create_api_endpoint", AiActionRisk.MEDIUM),
            Map.entry("update_api_endpoint", AiActionRisk.MEDIUM),
            Map.entry("create_test_case", AiActionRisk.MEDIUM),
            Map.entry("create_script", AiActionRisk.MEDIUM),
            Map.entry("create_workflow", AiActionRisk.MEDIUM),
            Map.entry("import_openapi_spec", AiActionRisk.MEDIUM),

            // HIGH: Live outbound HTTP execution, test suite runs, and multi-step workflows
            Map.entry("execute_saved_api", AiActionRisk.HIGH),
            Map.entry("execute_adhoc_http", AiActionRisk.HIGH),
            Map.entry("run_api_test_suite", AiActionRisk.HIGH),
            Map.entry("execute_workflow", AiActionRisk.HIGH)
    );

    public AiActionRisk classify(String toolName) {
        if (toolName == null || toolName.isBlank()) {
            return AiActionRisk.CRITICAL;
        }
        return TOOL_RISKS.getOrDefault(toolName.trim(), AiActionRisk.CRITICAL);
    }

    public boolean requiresConfirmation(AiActionRisk risk) {
        return risk != AiActionRisk.LOW;
    }

    public boolean isKnownTool(String toolName) {
        return toolName != null && TOOL_RISKS.containsKey(toolName.trim());
    }
}
