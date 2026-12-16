package com.shuklaji.apiaura.ai.graph.node;

import com.shuklaji.apiaura.ai.graph.AuraAgentState;
import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.api.repository.ApiEndpointRepository;
import com.shuklaji.apiaura.audit.util.AuditDiffUtil;
import com.shuklaji.apiaura.environment.entity.Environment;
import com.shuklaji.apiaura.environment.repository.EnvironmentRepository;
import com.shuklaji.apiaura.folder.entity.Folder;
import com.shuklaji.apiaura.folder.repository.FolderRepository;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import lombok.RequiredArgsConstructor;
import org.bsc.langgraph4j.action.NodeAction;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Loads sanitized project context (folders, endpoints, redacted environment keys, and focus hints)
 * at the start of each graph turn.
 */
@Component
@RequiredArgsConstructor
public class LoadContextNode implements NodeAction<AuraAgentState> {

    private static final int MAX_ENDPOINTS_IN_CONTEXT = 40;

    private final ProjectAccessHelper projectAccessHelper;
    private final FolderRepository folderRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final EnvironmentRepository environmentRepository;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> apply(AuraAgentState state) {
        UUID projectId = UUID.fromString(state.projectId());
        UUID userId = UUID.fromString(state.userId());

        Project project = projectAccessHelper.requireMember(projectId, userId);

        StringBuilder ctx = new StringBuilder();
        ctx.append("Project: ").append(project.getName())
                .append(" (id=").append(project.getId()).append(")");
        if (project.getBaseUrl() != null && !project.getBaseUrl().isBlank()) {
            ctx.append(", baseUrl=").append(project.getBaseUrl());
        }
        ctx.append("\n");

        List<Environment> envs = environmentRepository.findAllByProjectId(projectId);
        if (!envs.isEmpty()) {
            ctx.append("Environments:\n");
            for (Environment env : envs) {
                Map<String, Object> redactedVars = AuditDiffUtil.redact(env.getVariables());
                ctx.append("- ").append(env.getName())
                        .append(" (id=").append(env.getId())
                        .append(env.isDefault() ? ", default" : "")
                        .append("): keys=").append(redactedVars != null ? redactedVars.keySet() : List.of())
                        .append("\n");
            }
        }

        state.environmentId().ifPresent(envId ->
                ctx.append("Active Environment ID selected by user: ").append(envId).append("\n"));
        state.focusApiId().ifPresent(apiId ->
                ctx.append("Focused API ID in workbench: ").append(apiId).append("\n"));

        List<Folder> folders = folderRepository.findAllByProjectIdOrderBySortOrderAsc(projectId);
        int endpointCount = 0;
        if (!folders.isEmpty()) {
            ctx.append("Folders & API Endpoints:\n");
            for (Folder folder : folders) {
                ctx.append("- Folder '").append(folder.getName()).append("' (id=").append(folder.getId()).append(")\n");
                List<ApiEndpoint> apis = apiEndpointRepository.findAllByFolderIdOrderBySortOrderAsc(folder.getId());
                for (ApiEndpoint api : apis) {
                    if (endpointCount >= MAX_ENDPOINTS_IN_CONTEXT) {
                        ctx.append("  ... (more endpoints available via list_project_apis)\n");
                        break;
                    }
                    ctx.append("  * [").append(api.getMethod().name()).append("] ")
                            .append(api.getName())
                            .append(" -> ").append(api.getUrl())
                            .append(" (apiId=").append(api.getId()).append(")\n");
                    endpointCount++;
                }
            }
        }

        state.lastExecutionSummary().ifPresent(summary ->
                ctx.append("Latest Workbench Execution Context:\n").append(summary).append("\n"));

        Map<String, Object> updates = new LinkedHashMap<>();
        updates.put(AuraAgentState.PROJECT_CONTEXT, ctx.toString());
        updates.put(AuraAgentState.ITERATION_COUNT, 0);
        updates.put(AuraAgentState.GATE_DECISION, "");
        updates.put(AuraAgentState.PENDING_ACTION_IDS, List.of());
        updates.put(AuraAgentState.APPROVAL_DECISIONS, Map.of());
        updates.put(AuraAgentState.FINAL_RESPONSE, "");
        return updates;
    }
}
