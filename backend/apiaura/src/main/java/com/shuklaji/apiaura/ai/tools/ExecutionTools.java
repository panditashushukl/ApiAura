package com.shuklaji.apiaura.ai.tools;

import com.shuklaji.apiaura.api.dto.response.ApiEndpointResponse;
import com.shuklaji.apiaura.api.service.ApiEndpointService;
import com.shuklaji.apiaura.common.enums.HttpMethod;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.execution.dto.request.ExecuteHttpRequest;
import com.shuklaji.apiaura.execution.dto.request.ExecuteSavedApiRequest;
import com.shuklaji.apiaura.execution.dto.response.HttpExecutionResponse;
import com.shuklaji.apiaura.execution.service.HttpExecutionService;
import com.shuklaji.apiaura.testcase.dto.response.TestSuiteRunResponse;
import com.shuklaji.apiaura.testcase.service.TestCaseService;
import com.shuklaji.apiaura.workflow.dto.request.ExecuteWorkflowRequest;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowExecutionResponse;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowResponse;
import com.shuklaji.apiaura.workflow.service.WorkflowService;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * HIGH-risk execution tools that dispatch live HTTP traffic, test suites, or workflows after human confirmation.
 */
@Component
@RequiredArgsConstructor
public class ExecutionTools {

    private final HttpExecutionService httpExecutionService;
    private final ApiEndpointService apiEndpointService;
    private final TestCaseService testCaseService;
    private final WorkflowService workflowService;
    private final AiToolArgumentSupport argSupport;

    public List<ToolSpecification> toolSpecifications() {
        return List.of(
                ToolSpecification.builder()
                        .name("execute_saved_api")
                        .description("Execute a saved API endpoint in the current project using an environment and optional overrides.")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("apiId", "UUID of the saved API endpoint")
                                .addStringProperty("environmentId", "Optional environment UUID")
                                .addProperty("headerOverrides", JsonObjectSchema.builder().description("Optional header overrides map").build())
                                .addProperty("queryParamOverrides", JsonObjectSchema.builder().description("Optional query param overrides map").build())
                                .addStringProperty("bodyOverride", "Optional request body override")
                                .required("apiId")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("execute_adhoc_http")
                        .description("Execute a one-off ad-hoc HTTP request within the current project.")
                        .parameters(JsonObjectSchema.builder()
                                .addEnumProperty("method", List.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS"), "HTTP method")
                                .addStringProperty("url", "Target HTTP/HTTPS URL")
                                .addStringProperty("environmentId", "Optional environment UUID")
                                .addProperty("headers", JsonObjectSchema.builder().description("Optional HTTP headers map").build())
                                .addProperty("queryParams", JsonObjectSchema.builder().description("Optional query parameters map").build())
                                .addStringProperty("body", "Optional request body")
                                .required("method", "url")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("run_api_test_suite")
                        .description("Execute all enabled Test Cases configured for a saved API endpoint.")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("apiId", "UUID of the saved API endpoint")
                                .addStringProperty("environmentId", "Optional environment UUID")
                                .required("apiId")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("execute_workflow")
                        .description("Execute a multi-step API workflow in the current project.")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("workflowId", "UUID of the workflow to execute")
                                .addStringProperty("environmentId", "Optional environment UUID")
                                .addBooleanProperty("stopOnFailure", "Optional override for stopOnFailure")
                                .required("workflowId")
                                .build())
                        .build()
        );
    }

    public AiToolExecutionOutcome execute(String toolName, UUID projectId, UUID userId, Map<String, Object> args) {
        return switch (toolName) {
            case "execute_saved_api" -> executeSavedApi(projectId, userId, args);
            case "execute_adhoc_http" -> executeAdhocHttp(projectId, userId, args);
            case "run_api_test_suite" -> runApiTestSuite(projectId, userId, args);
            case "execute_workflow" -> executeWorkflow(projectId, userId, args);
            default -> throw new IllegalArgumentException("Unknown execution tool: " + toolName);
        };
    }

    private AiToolExecutionOutcome executeSavedApi(UUID projectId, UUID userId, Map<String, Object> args) {
        UUID apiId = argSupport.reqUuid(args, "apiId");
        ApiEndpointResponse api = apiEndpointService.getById(apiId, userId);
        if (!projectId.equals(api.getProjectId())) {
            throw new BadRequestException("Target API does not belong to the active project");
        }

        ExecuteSavedApiRequest req = new ExecuteSavedApiRequest();
        req.setEnvironmentId(argSupport.optUuid(args, "environmentId"));
        req.setHeaderOverrides(argSupport.optStringMap(args, "headerOverrides"));
        req.setQueryParamOverrides(argSupport.optStringMap(args, "queryParamOverrides"));
        req.setBodyOverride(argSupport.optString(args, "bodyOverride"));

        HttpExecutionResponse res = httpExecutionService.executeSavedApi(apiId, userId, req);
        Map<String, Object> result = summarizeHttpResponse(res);
        return new AiToolExecutionOutcome("EXECUTION", apiId, result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome executeAdhocHttp(UUID projectId, UUID userId, Map<String, Object> args) {
        ExecuteHttpRequest req = new ExecuteHttpRequest();
        req.setProjectId(projectId);
        req.setMethod(parseMethod(argSupport.reqString(args, "method")));
        req.setUrl(argSupport.reqString(args, "url"));
        req.setEnvironmentId(argSupport.optUuid(args, "environmentId"));
        req.setHeaders(argSupport.optStringMap(args, "headers"));
        req.setQueryParams(argSupport.optStringMap(args, "queryParams"));
        req.setBody(argSupport.optString(args, "body"));

        HttpExecutionResponse res = httpExecutionService.execute(userId, req);
        Map<String, Object> result = summarizeHttpResponse(res);
        return new AiToolExecutionOutcome("EXECUTION", projectId, result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome runApiTestSuite(UUID projectId, UUID userId, Map<String, Object> args) {
        UUID apiId = argSupport.reqUuid(args, "apiId");
        ApiEndpointResponse api = apiEndpointService.getById(apiId, userId);
        if (!projectId.equals(api.getProjectId())) {
            throw new BadRequestException("Target API does not belong to the active project");
        }

        TestSuiteRunResponse res = testCaseService.runByApi(apiId, userId, argSupport.optUuid(args, "environmentId"));
        Map<String, Object> result = Map.of("testSuiteRun", res);
        return new AiToolExecutionOutcome("TEST_CASE", apiId, result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome executeWorkflow(UUID projectId, UUID userId, Map<String, Object> args) {
        UUID workflowId = argSupport.reqUuid(args, "workflowId");
        WorkflowResponse wf = workflowService.getById(workflowId, userId);
        if (!projectId.equals(wf.getProjectId())) {
            throw new BadRequestException("Target workflow does not belong to the active project");
        }

        ExecuteWorkflowRequest req = new ExecuteWorkflowRequest();
        req.setEnvironmentId(argSupport.optUuid(args, "environmentId"));
        req.setStopOnFailure(argSupport.optBoolean(args, "stopOnFailure"));

        WorkflowExecutionResponse res = workflowService.execute(workflowId, userId, req);
        Map<String, Object> result = Map.of("workflowExecution", res);
        return new AiToolExecutionOutcome("WORKFLOW", workflowId, result, argSupport.toJson(result));
    }

    private Map<String, Object> summarizeHttpResponse(HttpExecutionResponse res) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("success", res.isSuccess());
        m.put("method", res.getMethod() != null ? res.getMethod().name() : null);
        m.put("resolvedUrl", res.getResolvedUrl());
        m.put("statusCode", res.getStatusCode());
        m.put("statusText", res.getStatusText());
        m.put("durationMs", res.getDurationMs());
        m.put("sizeBytes", res.getSizeBytes());
        String body = res.getBody();
        if (body != null && body.length() > 4000) {
            body = body.substring(0, 4000) + "\n... [truncated]";
        }
        m.put("body", body);
        m.put("error", res.getError());
        m.put("scriptLogs", res.getScriptLogs());
        m.put("scriptAssertions", res.getScriptAssertions());
        return m;
    }

    private HttpMethod parseMethod(String raw) {
        try {
            return HttpMethod.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported HTTP method: " + raw);
        }
    }
}
