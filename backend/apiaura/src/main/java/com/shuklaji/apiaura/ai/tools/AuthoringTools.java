package com.shuklaji.apiaura.ai.tools;

import com.shuklaji.apiaura.api.dto.request.CreateApiEndpointRequest;
import com.shuklaji.apiaura.api.dto.request.UpdateApiEndpointRequest;
import com.shuklaji.apiaura.api.dto.response.ApiEndpointResponse;
import com.shuklaji.apiaura.api.service.ApiEndpointService;
import com.shuklaji.apiaura.common.enums.HttpMethod;
import com.shuklaji.apiaura.common.enums.ScriptType;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.folder.dto.request.CreateFolderRequest;
import com.shuklaji.apiaura.folder.dto.response.FolderResponse;
import com.shuklaji.apiaura.folder.entity.Folder;
import com.shuklaji.apiaura.folder.repository.FolderRepository;
import com.shuklaji.apiaura.folder.service.FolderService;
import com.shuklaji.apiaura.project.service.ImportExportService;
import com.shuklaji.apiaura.script.dto.request.CreateScriptRequest;
import com.shuklaji.apiaura.script.dto.response.ScriptResponse;
import com.shuklaji.apiaura.script.service.ScriptExecutionService;
import com.shuklaji.apiaura.script.service.ScriptService;
import com.shuklaji.apiaura.testcase.dto.request.CreateTestCaseRequest;
import com.shuklaji.apiaura.testcase.dto.response.TestCaseResponse;
import com.shuklaji.apiaura.testcase.service.TestCaseService;
import com.shuklaji.apiaura.workflow.dto.request.CreateWorkflowRequest;
import com.shuklaji.apiaura.workflow.dto.request.WorkflowStepRequest;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowResponse;
import com.shuklaji.apiaura.workflow.service.WorkflowService;
import dev.langchain4j.agent.tool.ToolSpecification;
import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * MEDIUM-risk authoring tools that create or update workspace definitions after human confirmation.
 */
@Component
@RequiredArgsConstructor
public class AuthoringTools {

    private final FolderService folderService;
    private final FolderRepository folderRepository;
    private final ApiEndpointService apiEndpointService;
    private final TestCaseService testCaseService;
    private final ScriptService scriptService;
    private final ScriptExecutionService scriptExecutionService;
    private final WorkflowService workflowService;
    private final ImportExportService importExportService;
    private final AiToolArgumentSupport argSupport;

    public List<ToolSpecification> toolSpecifications() {
        JsonObjectSchema stepItemSchema = JsonObjectSchema.builder()
                .addStringProperty("apiId", "UUID of saved API endpoint to execute in this step")
                .addIntegerProperty("stepOrder", "Zero-based step order")
                .addIntegerProperty("delayMs", "Optional delay in milliseconds (0-10000)")
                .addIntegerProperty("expectedStatus", "Optional expected HTTP status code")
                .addBooleanProperty("continueOnError", "Whether workflow continues if this step fails")
                .addProperty("extractVariables", JsonObjectSchema.builder()
                        .description("Map of variableName -> JSON dot path (e.g. {\"token\": \"$.data.token\"})")
                        .build())
                .required("apiId")
                .build();

        return List.of(
                ToolSpecification.builder()
                        .name("create_folder")
                        .description("Create a new API folder inside the current project.")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("name", "Folder name")
                                .addStringProperty("description", "Optional description")
                                .addStringProperty("parentFolderId", "Optional parent folder UUID")
                                .required("name")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("create_api_endpoint")
                        .description("Create a new saved API endpoint inside a folder of the current project.")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("folderId", "Optional target folder UUID (uses first project folder or creates 'AI Generated' if omitted)")
                                .addStringProperty("name", "Descriptive API endpoint name")
                                .addEnumProperty("method", List.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS"), "HTTP method")
                                .addStringProperty("url", "Request URL or relative path")
                                .addStringProperty("description", "Optional endpoint description")
                                .addProperty("headers", JsonObjectSchema.builder().description("Optional HTTP headers map").build())
                                .addProperty("queryParams", JsonObjectSchema.builder().description("Optional query parameters map").build())
                                .addStringProperty("body", "Optional raw JSON or text request body")
                                .addProperty("authConfig", JsonObjectSchema.builder().description("Optional auth config map (type BEARER/BASIC/API_KEY)").build())
                                .required("name", "method", "url")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("update_api_endpoint")
                        .description("Update an existing saved API endpoint in the current project.")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("apiId", "UUID of API endpoint to update")
                                .addStringProperty("name", "Updated name")
                                .addEnumProperty("method", List.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS"), "Updated HTTP method")
                                .addStringProperty("url", "Updated URL")
                                .addStringProperty("description", "Updated description")
                                .addProperty("headers", JsonObjectSchema.builder().description("Updated HTTP headers map").build())
                                .addProperty("queryParams", JsonObjectSchema.builder().description("Updated query parameters map").build())
                                .addStringProperty("body", "Updated request body")
                                .required("apiId")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("create_test_case")
                        .description("Create an automated Test Case with expected status and JSON path assertions for an API endpoint.")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("apiId", "UUID of the target API endpoint")
                                .addStringProperty("name", "Test case name")
                                .addStringProperty("description", "Optional test description")
                                .addIntegerProperty("expectedStatus", "Expected HTTP status code (e.g. 200, 201, 400)")
                                .addProperty("assertions", JsonObjectSchema.builder()
                                        .description("Map of JSON path (e.g. '$.success' or 'data.id') to expected value")
                                        .build())
                                .addProperty("inputOverrides", JsonObjectSchema.builder()
                                        .description("Optional overrides map with headers, queryParams, or body")
                                        .build())
                                .required("apiId", "name")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("create_script")
                        .description("Create a sandboxed GraalJS PRE_REQUEST or POST_RESPONSE script on an API, folder, or project using the 'aura' API (aura.env, aura.request, aura.response, aura.test).")
                        .parameters(JsonObjectSchema.builder()
                                .addEnumProperty("targetType", List.of("API", "FOLDER", "PROJECT"), "Owner resource type")
                                .addStringProperty("targetId", "UUID of the API, folder, or project (defaults to current project if targetType is PROJECT)")
                                .addEnumProperty("type", List.of("PRE_REQUEST", "POST_RESPONSE"), "Script lifecycle stage")
                                .addStringProperty("content", "Valid JavaScript source code")
                                .required("targetType", "type", "content")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("create_workflow")
                        .description("Create a multi-step API execution workflow chaining saved API endpoints with variable extraction.")
                        .parameters(JsonObjectSchema.builder()
                                .addStringProperty("name", "Workflow name")
                                .addStringProperty("description", "Optional workflow description")
                                .addStringProperty("environmentId", "Optional environment UUID")
                                .addBooleanProperty("stopOnFailure", "Stop workflow if a step fails (default true)")
                                .addProperty("steps", JsonArraySchema.builder()
                                        .description("Ordered workflow steps")
                                        .items(stepItemSchema)
                                        .build())
                                .required("name", "steps")
                                .build())
                        .build(),
                ToolSpecification.builder()
                        .name("import_openapi_spec")
                        .description("Import an OpenAPI 3.x or Postman v2.1 JSON specification into the current project.")
                        .parameters(JsonObjectSchema.builder()
                                .addEnumProperty("format", List.of("OPENAPI", "POSTMAN"), "Import JSON format")
                                .addStringProperty("rawJson", "Raw OpenAPI or Postman JSON string")
                                .required("format", "rawJson")
                                .build())
                        .build()
        );
    }

    public AiToolExecutionOutcome execute(String toolName, UUID projectId, UUID userId, Map<String, Object> args) {
        return switch (toolName) {
            case "create_folder" -> createFolder(projectId, userId, args);
            case "create_api_endpoint" -> createApiEndpoint(projectId, userId, args);
            case "update_api_endpoint" -> updateApiEndpoint(projectId, userId, args);
            case "create_test_case" -> createTestCase(projectId, userId, args);
            case "create_script" -> createScript(projectId, userId, args);
            case "create_workflow" -> createWorkflow(projectId, userId, args);
            case "import_openapi_spec" -> importOpenApiSpec(projectId, userId, args);
            default -> throw new IllegalArgumentException("Unknown authoring tool: " + toolName);
        };
    }

    private AiToolExecutionOutcome createFolder(UUID projectId, UUID userId, Map<String, Object> args) {
        CreateFolderRequest req = new CreateFolderRequest();
        req.setProjectId(projectId);
        req.setName(argSupport.reqString(args, "name"));
        req.setDescription(argSupport.optString(args, "description"));
        req.setParentFolderId(argSupport.optUuid(args, "parentFolderId"));
        FolderResponse created = folderService.create(userId, req);
        Map<String, Object> result = Map.of("folder", created);
        return new AiToolExecutionOutcome("FOLDER", created.getId(), result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome createApiEndpoint(UUID projectId, UUID userId, Map<String, Object> args) {
        UUID folderId = argSupport.optUuid(args, "folderId");
        if (folderId == null) {
            folderId = resolveOrCreateDefaultFolderId(projectId, userId);
        }

        CreateApiEndpointRequest req = new CreateApiEndpointRequest();
        req.setFolderId(folderId);
        req.setName(argSupport.reqString(args, "name"));
        req.setMethod(parseMethod(argSupport.reqString(args, "method")));
        req.setUrl(argSupport.reqString(args, "url"));
        req.setDescription(argSupport.optString(args, "description"));
        req.setHeaders(argSupport.optObjectMap(args, "headers"));
        req.setQueryParams(argSupport.optObjectMap(args, "queryParams"));
        req.setBody(argSupport.optString(args, "body"));
        req.setAuthConfig(argSupport.optObjectMap(args, "authConfig"));

        ApiEndpointResponse created = apiEndpointService.create(userId, req);
        Map<String, Object> result = Map.of("api", created);
        return new AiToolExecutionOutcome("API", created.getId(), result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome updateApiEndpoint(UUID projectId, UUID userId, Map<String, Object> args) {
        UUID apiId = argSupport.reqUuid(args, "apiId");
        ApiEndpointResponse existing = apiEndpointService.getById(apiId, userId);
        if (!projectId.equals(existing.getProjectId())) {
            throw new BadRequestException("Target API does not belong to the active project");
        }

        UpdateApiEndpointRequest req = new UpdateApiEndpointRequest();
        req.setName(argSupport.optString(args, "name"));
        String methodRaw = argSupport.optString(args, "method");
        if (methodRaw != null && !methodRaw.isBlank()) {
            req.setMethod(parseMethod(methodRaw));
        }
        req.setUrl(argSupport.optString(args, "url"));
        req.setDescription(argSupport.optString(args, "description"));
        req.setHeaders(argSupport.optObjectMap(args, "headers"));
        req.setQueryParams(argSupport.optObjectMap(args, "queryParams"));
        req.setBody(argSupport.optString(args, "body"));

        ApiEndpointResponse updated = apiEndpointService.update(apiId, userId, req);
        Map<String, Object> result = Map.of("api", updated);
        return new AiToolExecutionOutcome("API", updated.getId(), result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome createTestCase(UUID projectId, UUID userId, Map<String, Object> args) {
        UUID apiId = argSupport.reqUuid(args, "apiId");
        ApiEndpointResponse api = apiEndpointService.getById(apiId, userId);
        if (!projectId.equals(api.getProjectId())) {
            throw new BadRequestException("Target API does not belong to the active project");
        }

        CreateTestCaseRequest req = new CreateTestCaseRequest();
        req.setApiId(apiId);
        req.setName(argSupport.reqString(args, "name"));
        req.setDescription(argSupport.optString(args, "description"));
        req.setExpectedStatus(argSupport.optInt(args, "expectedStatus"));
        req.setAssertions(argSupport.optObjectMap(args, "assertions"));
        req.setInputOverrides(argSupport.optObjectMap(args, "inputOverrides"));
        req.setEnabled(true);

        TestCaseResponse created = testCaseService.create(userId, req);
        Map<String, Object> result = Map.of("testCase", created);
        return new AiToolExecutionOutcome("TEST_CASE", created.getId(), result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome createScript(UUID projectId, UUID userId, Map<String, Object> args) {
        String targetType = argSupport.reqString(args, "targetType").toUpperCase(Locale.ROOT);
        ScriptType scriptType = ScriptType.valueOf(argSupport.reqString(args, "type").toUpperCase(Locale.ROOT));
        String content = argSupport.reqString(args, "content");

        String syntaxError = scriptExecutionService.validateJavaScriptSyntax(content);
        if (syntaxError != null) {
            throw new BadRequestException("GraalJS script syntax validation failed: " + syntaxError);
        }

        CreateScriptRequest req = new CreateScriptRequest();
        req.setType(scriptType);
        req.setLanguage("JAVASCRIPT");
        req.setContent(content);
        req.setEnabled(true);

        switch (targetType) {
            case "PROJECT" -> req.setProjectId(projectId);
            case "FOLDER" -> req.setFolderId(argSupport.reqUuid(args, "targetId"));
            case "API" -> {
                UUID apiId = argSupport.reqUuid(args, "targetId");
                ApiEndpointResponse api = apiEndpointService.getById(apiId, userId);
                if (!projectId.equals(api.getProjectId())) {
                    throw new BadRequestException("Target API does not belong to the active project");
                }
                req.setApiId(apiId);
            }
            default -> throw new BadRequestException("Invalid targetType: " + targetType);
        }

        ScriptResponse created = scriptService.create(userId, req);
        Map<String, Object> result = Map.of("script", created);
        return new AiToolExecutionOutcome("SCRIPT", created.getId(), result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome createWorkflow(UUID projectId, UUID userId, Map<String, Object> args) {
        CreateWorkflowRequest req = new CreateWorkflowRequest();
        req.setProjectId(projectId);
        req.setName(argSupport.reqString(args, "name"));
        req.setDescription(argSupport.optString(args, "description"));
        req.setEnvironmentId(argSupport.optUuid(args, "environmentId"));
        Boolean stopOnFailure = argSupport.optBoolean(args, "stopOnFailure");
        req.setStopOnFailure(stopOnFailure == null || stopOnFailure);

        List<Map<String, Object>> rawSteps = argSupport.optListOfMaps(args, "steps");
        if (rawSteps.isEmpty()) {
            throw new BadRequestException("Workflow must include at least one step");
        }

        List<WorkflowStepRequest> stepRequests = new ArrayList<>();
        for (int i = 0; i < rawSteps.size(); i++) {
            Map<String, Object> s = rawSteps.get(i);
            WorkflowStepRequest step = new WorkflowStepRequest();
            step.setApiId(argSupport.reqUuid(s, "apiId"));
            Integer order = argSupport.optInt(s, "stepOrder");
            step.setStepOrder(order != null ? order : i);
            Integer delay = argSupport.optInt(s, "delayMs");
            step.setDelayMs(delay != null ? delay : 0);
            step.setExpectedStatus(argSupport.optInt(s, "expectedStatus"));
            step.setExtractVariables(argSupport.optObjectMap(s, "extractVariables"));
            step.setHeaderOverrides(argSupport.optObjectMap(s, "headerOverrides"));
            step.setQueryParamOverrides(argSupport.optObjectMap(s, "queryParamOverrides"));
            step.setBodyOverride(argSupport.optString(s, "bodyOverride"));
            Boolean continueOnError = argSupport.optBoolean(s, "continueOnError");
            step.setContinueOnError(continueOnError != null && continueOnError);
            step.setEnabled(true);
            stepRequests.add(step);
        }
        req.setSteps(stepRequests);

        WorkflowResponse created = workflowService.create(userId, req);
        Map<String, Object> result = Map.of("workflow", created);
        return new AiToolExecutionOutcome("WORKFLOW", created.getId(), result, argSupport.toJson(result));
    }

    private AiToolExecutionOutcome importOpenApiSpec(UUID projectId, UUID userId, Map<String, Object> args) {
        String format = argSupport.reqString(args, "format");
        String rawJson = argSupport.reqString(args, "rawJson");
        Map<String, Object> summary = importExportService.importCollection(projectId, userId, format, rawJson);
        return new AiToolExecutionOutcome("PROJECT", projectId, new LinkedHashMap<>(summary), argSupport.toJson(summary));
    }

    private UUID resolveOrCreateDefaultFolderId(UUID projectId, UUID userId) {
        List<Folder> existing = folderRepository.findAllByProjectIdOrderBySortOrderAsc(projectId);
        if (!existing.isEmpty()) {
            return existing.get(0).getId();
        }
        CreateFolderRequest folderReq = new CreateFolderRequest();
        folderReq.setProjectId(projectId);
        folderReq.setName("AI Generated");
        folderReq.setDescription("Folder created automatically for AI-authored endpoints");
        return folderService.create(userId, folderReq).getId();
    }

    private HttpMethod parseMethod(String raw) {
        try {
            return HttpMethod.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Unsupported HTTP method: " + raw);
        }
    }
}
