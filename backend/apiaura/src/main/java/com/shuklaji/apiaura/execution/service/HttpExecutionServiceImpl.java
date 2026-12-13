package com.shuklaji.apiaura.execution.service;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.api.repository.ApiEndpointRepository;
import com.shuklaji.apiaura.audit.service.AuditEventPublisher;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.enums.HttpMethod;
import com.shuklaji.apiaura.common.enums.ScriptType;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.environment.entity.Environment;
import com.shuklaji.apiaura.environment.repository.EnvironmentRepository;
import com.shuklaji.apiaura.execution.dto.request.ExecuteHttpRequest;
import com.shuklaji.apiaura.execution.dto.request.ExecuteSavedApiRequest;
import com.shuklaji.apiaura.execution.dto.response.HttpExecutionResponse;
import com.shuklaji.apiaura.execution.dto.response.ScriptAssertionResult;
import com.shuklaji.apiaura.execution.entity.ExecutionLog;
import com.shuklaji.apiaura.execution.repository.ExecutionLogRepository;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import com.shuklaji.apiaura.script.entity.Script;
import com.shuklaji.apiaura.script.repository.ScriptRepository;
import com.shuklaji.apiaura.script.service.ScriptExecutionResult;
import com.shuklaji.apiaura.script.service.ScriptExecutionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class HttpExecutionServiceImpl implements HttpExecutionService {

    private static final Pattern VARIABLE_PATTERN = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_.-]+)\\s*}}");
    private static final Set<String> RESTRICTED_HEADERS = Set.of(
            "connection", "content-length", "expect", "host", "upgrade"
    );
    private static final int MAX_LOG_BODY_LENGTH = 16_000;

    private final ApiEndpointRepository apiEndpointRepository;
    private final EnvironmentRepository environmentRepository;
    private final ProjectAccessHelper projectAccessHelper;
    private final ScriptRepository scriptRepository;
    private final ScriptExecutionService scriptExecutionService;
    private final ExecutionLogRepository executionLogRepository;
    private final AuditEventPublisher auditPublisher;

    @Override
    @Transactional
    public HttpExecutionResponse execute(UUID userId, ExecuteHttpRequest request) {
        Map<String, Object> variables = new LinkedHashMap<>();
        UUID projectId = request.getProjectId();

        if (request.getEnvironmentId() != null) {
            Environment env = environmentRepository.findById(request.getEnvironmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Environment not found"));
            projectAccessHelper.requireMember(env.getProject().getId(), userId);
            projectId = env.getProject().getId();
            if (env.getVariables() != null) {
                variables.putAll(env.getVariables());
            }
        }

        Map<String, String> headers = request.getHeaders() != null
                ? new LinkedHashMap<>(request.getHeaders())
                : new LinkedHashMap<>();
        Map<String, String> queryParams = request.getQueryParams() != null
                ? new LinkedHashMap<>(request.getQueryParams())
                : new LinkedHashMap<>();

        applyAuthConfig(request.getAuthConfig(), headers, queryParams);

        HttpExecutionResponse response = sendHttpRequest(
                request.getMethod(),
                request.getUrl(),
                headers,
                queryParams,
                request.getBody(),
                variables,
                List.of(),
                List.of(),
                request.getTimeoutMs() != null ? request.getTimeoutMs() : 30000,
                request.getFollowRedirects() == null || request.getFollowRedirects()
        );

        saveLog(userId, projectId, null, null, response);
        if (projectId != null) {
            auditPublisher.publishExecution(
                    null, projectId, AuditEntityType.WORKBENCH, null,
                    request.getMethod() + " " + response.getResolvedUrl(),
                    userId, null,
                    Map.of(
                            "mode", "AD_HOC",
                            "method", response.getMethod().name(),
                            "resolvedUrl", response.getResolvedUrl(),
                            "statusCode", response.getStatusCode() != null ? response.getStatusCode() : 0,
                            "success", response.isSuccess(),
                            "durationMs", response.getDurationMs()
                    )
            );
        }
        return response;
    }

    @Override
    @Transactional
    public HttpExecutionResponse executeSavedApi(UUID apiId, UUID userId, ExecuteSavedApiRequest request) {
        ApiEndpoint api = apiEndpointRepository.findById(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found"));
        Project project = api.getFolder().getProject();
        projectAccessHelper.requireMember(project.getId(), userId);

        ExecuteSavedApiRequest effectiveReq = request != null ? request : new ExecuteSavedApiRequest();
        Map<String, Object> variables = new LinkedHashMap<>(
                resolveEnvironmentVariables(project.getId(), effectiveReq.getEnvironmentId())
        );

        HttpExecutionResponse response = executeApiWithVariables(api, variables, effectiveReq);
        saveLog(userId, project.getId(), api.getId(), null, response);
        auditPublisher.publishExecution(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                project.getId(), AuditEntityType.WORKBENCH, api.getId(), api.getName(),
                userId, null,
                Map.of(
                        "mode", "SAVED_API",
                        "method", response.getMethod().name(),
                        "resolvedUrl", response.getResolvedUrl(),
                        "statusCode", response.getStatusCode() != null ? response.getStatusCode() : 0,
                        "success", response.isSuccess(),
                        "durationMs", response.getDurationMs()
                )
        );
        return response;
    }

    @Override
    public HttpExecutionResponse executeApiWithVariables(
            ApiEndpoint api,
            Map<String, Object> runtimeVariables,
            ExecuteSavedApiRequest overrides
    ) {
        Project project = api.getFolder().getProject();
        UUID folderId = api.getFolder().getId();
        ExecuteSavedApiRequest effectiveReq = overrides != null ? overrides : new ExecuteSavedApiRequest();
        Map<String, Object> variables = runtimeVariables != null ? runtimeVariables : new LinkedHashMap<>();

        String rawUrl = api.getUrl();
        if (rawUrl.startsWith("/") && project.getBaseUrl() != null && !project.getBaseUrl().isBlank()) {
            String base = project.getBaseUrl().endsWith("/")
                    ? project.getBaseUrl().substring(0, project.getBaseUrl().length() - 1)
                    : project.getBaseUrl();
            rawUrl = base + rawUrl;
        }

        Map<String, String> mergedHeaders = toStringMap(api.getHeaders());
        if (effectiveReq.getHeaderOverrides() != null) {
            mergedHeaders.putAll(effectiveReq.getHeaderOverrides());
        }

        Map<String, String> mergedQueryParams = toStringMap(api.getQueryParams());
        if (effectiveReq.getQueryParamOverrides() != null) {
            mergedQueryParams.putAll(effectiveReq.getQueryParamOverrides());
        }

        applyAuthConfig(api.getAuthConfig(), mergedHeaders, mergedQueryParams);

        String body = effectiveReq.getBodyOverride() != null ? effectiveReq.getBodyOverride() : api.getBody();

        List<Script> preScripts = loadScripts(project.getId(), folderId, api.getId(), ScriptType.PRE_REQUEST);
        List<Script> postScripts = loadScripts(project.getId(), folderId, api.getId(), ScriptType.POST_RESPONSE);

        return sendHttpRequest(
                api.getMethod(),
                rawUrl,
                mergedHeaders,
                mergedQueryParams,
                body,
                variables,
                preScripts,
                postScripts,
                effectiveReq.getTimeoutMs() != null ? effectiveReq.getTimeoutMs() : 30000,
                effectiveReq.getFollowRedirects() == null || effectiveReq.getFollowRedirects()
        );
    }

    private List<Script> loadScripts(UUID projectId, UUID folderId, UUID apiId, ScriptType type) {
        List<Script> collected = new ArrayList<>();
        collected.addAll(scriptRepository.findAllByProjectIdAndTypeAndEnabledTrue(projectId, type));
        collected.addAll(scriptRepository.findAllByFolderIdAndTypeAndEnabledTrue(folderId, type));
        collected.addAll(scriptRepository.findAllByApiIdAndTypeAndEnabledTrue(apiId, type));
        return collected;
    }

    private void applyAuthConfig(
            Map<String, Object> authConfig,
            Map<String, String> headers,
            Map<String, String> queryParams
    ) {
        if (authConfig == null || authConfig.isEmpty()) {
            return;
        }
        String type = authConfig.get("type") != null ? String.valueOf(authConfig.get("type")).toUpperCase() : "NONE";
        switch (type) {
            case "BEARER" -> {
                Object token = authConfig.get("token");
                if (token != null && !String.valueOf(token).isBlank()) {
                    headers.putIfAbsent("Authorization", "Bearer " + token);
                }
            }
            case "BASIC" -> {
                String username = authConfig.get("username") != null ? String.valueOf(authConfig.get("username")) : "";
                String password = authConfig.get("password") != null ? String.valueOf(authConfig.get("password")) : "";
                String encoded = Base64.getEncoder().encodeToString((username + ":" + password).getBytes(StandardCharsets.UTF_8));
                headers.putIfAbsent("Authorization", "Basic " + encoded);
            }
            case "API_KEY" -> {
                String key = authConfig.get("key") != null ? String.valueOf(authConfig.get("key")) : "";
                String value = authConfig.get("value") != null ? String.valueOf(authConfig.get("value")) : "";
                String addTo = authConfig.get("addTo") != null ? String.valueOf(authConfig.get("addTo")).toUpperCase() : "HEADER";
                if (!key.isBlank()) {
                    if ("QUERY".equals(addTo)) {
                        queryParams.putIfAbsent(key, value);
                    } else {
                        headers.putIfAbsent(key, value);
                    }
                }
            }
            default -> {
            }
        }
    }

    private Map<String, Object> resolveEnvironmentVariables(UUID projectId, UUID environmentId) {
        if (environmentId != null) {
            Environment env = environmentRepository.findById(environmentId)
                    .orElseThrow(() -> new ResourceNotFoundException("Environment not found"));
            if (!env.getProject().getId().equals(projectId)) {
                throw new BadRequestException("Environment does not belong to this API's project");
            }
            return env.getVariables() != null ? env.getVariables() : Collections.emptyMap();
        }
        return environmentRepository.findByProjectIdAndIsDefaultTrue(projectId)
                .map(Environment::getVariables)
                .orElse(Collections.emptyMap());
    }

    private HttpExecutionResponse sendHttpRequest(
            HttpMethod method,
            String rawUrl,
            Map<String, String> rawHeaders,
            Map<String, String> rawQueryParams,
            String rawBody,
            Map<String, Object> variables,
            List<Script> preScripts,
            List<Script> postScripts,
            int timeoutMs,
            boolean followRedirects
    ) {
        long startNanos = System.nanoTime();
        List<String> allLogs = new ArrayList<>();
        List<ScriptAssertionResult> allAssertions = new ArrayList<>();

        Map<String, String> workingHeaders = rawHeaders != null ? new LinkedHashMap<>(rawHeaders) : new LinkedHashMap<>();

        if (preScripts != null && !preScripts.isEmpty()) {
            ScriptExecutionResult preResult = scriptExecutionService.executeScripts(
                    preScripts,
                    variables,
                    workingHeaders,
                    method.name(),
                    rawUrl,
                    null,
                    null
            );
            variables.putAll(preResult.getUpdatedVariables());
            workingHeaders = preResult.getUpdatedHeaders();
            allLogs.addAll(preResult.getLogs());
            allAssertions.addAll(preResult.getAssertions());
        }

        String resolvedUrl = interpolate(rawUrl, variables).trim();

        try {
            URI uri = buildUri(resolvedUrl, rawQueryParams, variables);
            String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase() : "";
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                throw new BadRequestException("Only http and https URLs are supported");
            }

            HttpRequest.Builder reqBuilder = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(Duration.ofMillis(timeoutMs));

            for (Map.Entry<String, String> entry : workingHeaders.entrySet()) {
                if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null) {
                    continue;
                }
                String headerName = entry.getKey().trim();
                if (RESTRICTED_HEADERS.contains(headerName.toLowerCase())) {
                    continue;
                }
                reqBuilder.header(headerName, interpolate(entry.getValue(), variables));
            }

            String resolvedBody = rawBody != null ? interpolate(rawBody, variables) : null;
            HttpRequest.BodyPublisher bodyPublisher = (resolvedBody != null && supportsBody(method))
                    ? HttpRequest.BodyPublishers.ofString(resolvedBody, StandardCharsets.UTF_8)
                    : HttpRequest.BodyPublishers.noBody();

            reqBuilder.method(method.name(), bodyPublisher);

            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofMillis(timeoutMs))
                    .followRedirects(followRedirects ? HttpClient.Redirect.NORMAL : HttpClient.Redirect.NEVER)
                    .build();

            HttpResponse<byte[]> response = client.send(reqBuilder.build(), HttpResponse.BodyHandlers.ofByteArray());
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;

            byte[] responseBytes = response.body() != null ? response.body() : new byte[0];
            String responseBody = new String(responseBytes, StandardCharsets.UTF_8);
            HttpStatus httpStatus = HttpStatus.resolve(response.statusCode());

            if (postScripts != null && !postScripts.isEmpty()) {
                ScriptExecutionResult postResult = scriptExecutionService.executeScripts(
                        postScripts,
                        variables,
                        workingHeaders,
                        method.name(),
                        uri.toString(),
                        response.statusCode(),
                        responseBody
                );
                variables.putAll(postResult.getUpdatedVariables());
                allLogs.addAll(postResult.getLogs());
                allAssertions.addAll(postResult.getAssertions());
            }

            return HttpExecutionResponse.builder()
                    .success(true)
                    .method(method)
                    .resolvedUrl(uri.toString())
                    .statusCode(response.statusCode())
                    .statusText(httpStatus != null ? httpStatus.getReasonPhrase() : "")
                    .headers(response.headers().map())
                    .body(responseBody)
                    .durationMs(durationMs)
                    .sizeBytes(responseBytes.length)
                    .scriptLogs(allLogs)
                    .scriptAssertions(allAssertions)
                    .build();
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            long durationMs = (System.nanoTime() - startNanos) / 1_000_000L;
            return HttpExecutionResponse.builder()
                    .success(false)
                    .method(method)
                    .resolvedUrl(resolvedUrl)
                    .durationMs(durationMs)
                    .sizeBytes(0)
                    .error(ex.getMessage() != null ? ex.getMessage() : ex.getClass().getSimpleName())
                    .scriptLogs(allLogs)
                    .scriptAssertions(allAssertions)
                    .build();
        }
    }

    private void saveLog(UUID userId, UUID projectId, UUID apiId, UUID workflowId, HttpExecutionResponse response) {
        if (response == null) return;
        try {
            ExecutionLog log = new ExecutionLog();
            log.setUserId(userId);
            log.setProjectId(projectId);
            log.setApiId(apiId);
            log.setWorkflowId(workflowId);
            log.setMethod(response.getMethod());
            log.setResolvedUrl(response.getResolvedUrl() != null ? response.getResolvedUrl() : "");
            log.setStatusCode(response.getStatusCode());
            log.setSuccess(response.isSuccess());
            log.setDurationMs(response.getDurationMs());
            log.setSizeBytes(response.getSizeBytes());
            String body = response.getBody();
            if (body != null && body.length() > MAX_LOG_BODY_LENGTH) {
                body = body.substring(0, MAX_LOG_BODY_LENGTH) + "\n... [truncated]";
            }
            log.setResponseBody(body);
            log.setError(response.getError());
            executionLogRepository.save(log);
        } catch (Exception ignored) {
            // Never let history persistence break live request execution
        }
    }

    private URI buildUri(String baseUrl, Map<String, String> queryParams, Map<String, Object> variables) {
        if (queryParams == null || queryParams.isEmpty()) {
            return URI.create(baseUrl);
        }

        StringBuilder sb = new StringBuilder(baseUrl);
        boolean hasQuery = baseUrl.contains("?");
        for (Map.Entry<String, String> entry : queryParams.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                continue;
            }
            sb.append(hasQuery ? '&' : '?');
            hasQuery = true;
            String key = URLEncoder.encode(interpolate(entry.getKey(), variables), StandardCharsets.UTF_8);
            String val = entry.getValue() != null
                    ? URLEncoder.encode(interpolate(entry.getValue(), variables), StandardCharsets.UTF_8)
                    : "";
            sb.append(key).append('=').append(val);
        }
        return URI.create(sb.toString());
    }

    private boolean supportsBody(HttpMethod method) {
        return method == HttpMethod.POST
                || method == HttpMethod.PUT
                || method == HttpMethod.PATCH
                || method == HttpMethod.DELETE;
    }

    private String interpolate(String input, Map<String, Object> variables) {
        if (input == null || variables == null || variables.isEmpty()) {
            return input;
        }
        Matcher matcher = VARIABLE_PATTERN.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (matcher.find()) {
            String key = matcher.group(1);
            Object val = variables.get(key);
            String replacement = val != null ? String.valueOf(val) : matcher.group(0);
            matcher.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private Map<String, String> toStringMap(Map<String, Object> source) {
        Map<String, String> result = new HashMap<>();
        if (source != null) {
            source.forEach((k, v) -> {
                if (k != null && v != null) {
                    result.put(k, String.valueOf(v));
                }
            });
        }
        return result;
    }
}
