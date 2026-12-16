package com.shuklaji.apiaura.ai.tools;

import com.shuklaji.apiaura.api.dto.response.ApiEndpointResponse;
import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.api.repository.ApiEndpointRepository;
import com.shuklaji.apiaura.api.service.ApiEndpointService;
import com.shuklaji.apiaura.audit.util.AuditDiffUtil;
import com.shuklaji.apiaura.environment.dto.response.EnvironmentResponse;
import com.shuklaji.apiaura.environment.service.EnvironmentService;
import com.shuklaji.apiaura.execution.entity.ExecutionLog;
import com.shuklaji.apiaura.execution.repository.ExecutionLogRepository;
import com.shuklaji.apiaura.folder.entity.Folder;
import com.shuklaji.apiaura.folder.repository.FolderRepository;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import com.shuklaji.apiaura.script.dto.response.ScriptResponse;
import com.shuklaji.apiaura.script.service.ScriptService;
import com.shuklaji.apiaura.testcase.dto.response.TestCaseResponse;
import com.shuklaji.apiaura.testcase.service.TestCaseService;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowResponse;
import com.shuklaji.apiaura.workflow.service.WorkflowService;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Read-only (LOW risk) inspection tools scoped strictly to the active project.
 */
@Component
@RequiredArgsConstructor
public class ProjectInspectTools {

    private static final int MAX_BODY_PREVIEW_CHARS = 2000;

    private final ProjectAccessHelper projectAccessHelper;
    private final FolderRepository folderRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final ApiEndpointService apiEndpointService;
    private final EnvironmentService environmentService;
    private final ExecutionLogRepository executionLogRepository;
    private final ScriptService scriptService;
    private final TestCaseService testCaseService;
    private final WorkflowService workflowService;
    private final AiToolArgumentSupport argSupport;

    public List<ToolSpecification> toolSpecifications() {
        return List.of(
                ToolSpecification.builder()
                        .name("list_project_apis")
                        .description("List all folders and saved API endpoints (method, URL, id, description) in the current project.")
                        .parameters(JsonObjectSchema.builder().build())
                        .build(),
                ToolSpecification.builder()
                        .name("get_api_details")
                        .description("Inspect full details of a saved API endpoint including headers, body, scripts, and test cases (secrets redacted).")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("apiId", "UUID of the API endpoint to inspect")
                                .required("apiId")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("list_environments")
                        .description("List environments and their variable keys for the current project (sensitive secret values are redacted).")
                        .parameters(JsonObjectSchema.builder().build())
                        .build(),
                ToolSpecification.builder()
                        .name("inspect_execution_logs")
                        .description("Inspect recent HTTP execution logs for the current project to diagnose failures, latency, or status codes.")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("apiId", "Optional UUID of a specific API endpoint to filter by")
                                .addBooleanProperty("onlyFailures", "Optional flag to return only failed executions")
                                .addIntegerProperty("limit", "Optional max log entries (1..25, default 10)")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("list_workflows")
                        .description("List multi-step API workflows and their configured steps in the current project.")
                        .parameters(JsonObjectSchema.builder().build())
                        .build()
        );
    }

    public AiToolExecutionOutcome execute(String toolName, UUID projectId, UUID userId, Map<String, Object> args) {
        return switch (toolName) {
            case "list_project_apis" -> listProjectApis(projectId, userId);
            case "get_api_details" -> getApiDetails(projectId, userId, args);
            case "list_environments" -> listEnvironments(projectId, userId);
            case "inspect_execution_logs" -> inspectExecutionLogs(projectId, userId, args);
            case "list_workflows" -> listWorkflows(projectId, userId);
            default -> throw new IllegalArgumentException("Unknown inspect tool: " + toolName);
        };
    }

    private AiToolExecutionOutcome listProjectApis(UUID projectId, UUID userId) {
        projectAccessHelper.requireMember(projectId, userId);
        List<Folder> folders = folderRepository.findAllByProjectIdOrderBySortOrderAsc(projectId);
        List<Map<String, Object>> folderTrees = new ArrayList<>();
        for (Folder f : folders) {
            List<ApiEndpoint> apis = apiEndpointRepository.findAllByFolderIdOrderBySortOrderAsc(f.getId());
            List<Map<String, Object>> apiItems = apis.stream().map(a -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", a.getId().toString());
                m.put("name", a.getName());
                m.put("method", a.getMethod().name());
                m.put("url", a.getUrl());
                m.put("description", a.getDescription());
                return m;
            }).toList();
            Map<String, Object> fm = new LinkedHashMap<>();
            fm.put("folderId", f.getId().toString());
            fm.put("name", f.getName());
            fm.put("parentFolderId", f.getParentFolder() != null ? f.getParentFolder().getId().toString() : null);
            fm.put("apis", apiItems);
            folderTrees.add(fm);
        }
        Map<String, Object> result = Map.of("projectId", projectId.toString(), "folders", folderTrees);
        return new AiToolExecutionOutcome("PROJECT", projectId, result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome getApiDetails(UUID projectId, UUID userId, Map<String, Object> args) {
        UUID apiId = argSupport.reqUuid(args, "apiId");
        ApiEndpointResponse api = apiEndpointService.getById(apiId, userId);
        if (!projectId.equals(api.getProjectId())) {
            throw new IllegalArgumentException("API does not belong to the active project");
        }
        List<ScriptResponse> scripts = scriptService.getScripts(null, null, apiId, userId);
        List<TestCaseResponse> testCases = testCaseService.getByApi(apiId, userId);

        Map<String, Object> apiView = new LinkedHashMap<>();
        apiView.put("id", api.getId().toString());
        apiView.put("folderId", api.getFolderId().toString());
        apiView.put("name", api.getName());
        apiView.put("description", api.getDescription());
        apiView.put("method", api.getMethod().name());
        apiView.put("url", api.getUrl());
        apiView.put("headers", AuditDiffUtil.redact(api.getHeaders()));
        apiView.put("queryParams", api.getQueryParams());
        apiView.put("body", truncate(api.getBody(), MAX_BODY_PREVIEW_CHARS));
        apiView.put("authConfig", AuditDiffUtil.redact(api.getAuthConfig()));
        apiView.put("scripts", scripts);
        apiView.put("testCases", testCases);

        return new AiToolExecutionOutcome("API", apiId, apiView, argSupport.toJson(apiView));
    }

    private AiToolExecutionOutcome listEnvironments(UUID projectId, UUID userId) {
        List<EnvironmentResponse> envs = environmentService.getByProject(projectId, userId);
        List<Map<String, Object>> sanitized = envs.stream().map(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.getId().toString());
            m.put("name", e.getName());
            m.put("isDefault", e.isDefault());
            m.put("variables", AuditDiffUtil.redact(e.getVariables()));
            return m;
        }).toList();
        Map<String, Object> result = Map.of("environments", sanitized);
        return new AiToolExecutionOutcome("ENVIRONMENT", projectId, result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome inspectExecutionLogs(UUID projectId, UUID userId, Map<String, Object> args) {
        projectAccessHelper.requireMember(projectId, userId);
        UUID filterApiId = argSupport.optUuid(args, "apiId");
        boolean onlyFailures = Boolean.TRUE.equals(argSupport.optBoolean(args, "onlyFailures"));
        Integer rawLimit = argSupport.optInt(args, "limit");
        int limit = rawLimit != null ? Math.min(Math.max(rawLimit, 1), 25) : 10;

        List<ExecutionLog> logs = executionLogRepository.findTop50ByProjectIdOrderByCreatedAtDesc(projectId);
        List<Map<String, Object>> items = logs.stream()
                .filter(l -> filterApiId == null || filterApiId.equals(l.getApiId()))
                .filter(l -> !onlyFailures || !l.isSuccess() || (l.getStatusCode() != null && l.getStatusCode() >= 400))
                .limit(limit)
                .map(l -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", l.getId().toString());
                    m.put("apiId", l.getApiId() != null ? l.getApiId().toString() : null);
                    m.put("method", l.getMethod().name());
                    m.put("resolvedUrl", l.getResolvedUrl());
                    m.put("statusCode", l.getStatusCode());
                    m.put("success", l.isSuccess());
                    m.put("durationMs", l.getDurationMs());
                    m.put("error", l.getError());
                    m.put("responseBodyPreview", truncate(l.getResponseBody(), MAX_BODY_PREVIEW_CHARS));
                    m.put("createdAt", l.getCreatedAt() != null ? l.getCreatedAt().toString() : null);
                    return m;
                }).toList();

        Map<String, Object> result = Map.of("count", items.size(), "logs", items);
        return new AiToolExecutionOutcome("EXECUTION", projectId, result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome listWorkflows(UUID projectId, UUID userId) {
        List<WorkflowResponse> workflows = workflowService.getByProject(projectId, userId);
        Map<String, Object> result = Map.of("workflows", workflows);
        return new AiToolExecutionOutcome("WORKFLOW", projectId, result, argSupport.toJson(result));
    }

    private String truncate(String val, int max) {
        if (val == null || val.length() <= max) {
            return val;
        }
        return val.substring(0, max) + "\n... [truncated]";
    }
}
