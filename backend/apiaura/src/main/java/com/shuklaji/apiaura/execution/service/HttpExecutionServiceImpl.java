package com.shuklaji.apiaura.execution.service;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.api.repository.ApiEndpointRepository;
import com.shuklaji.apiaura.common.enums.HttpMethod;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.environment.entity.Environment;
import com.shuklaji.apiaura.environment.repository.EnvironmentRepository;
import com.shuklaji.apiaura.execution.dto.request.ExecuteHttpRequest;
import com.shuklaji.apiaura.execution.dto.request.ExecuteSavedApiRequest;
import com.shuklaji.apiaura.execution.dto.response.HttpExecutionResponse;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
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
import java.util.Collections;
import java.util.HashMap;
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

    private final ApiEndpointRepository apiEndpointRepository;
    private final EnvironmentRepository environmentRepository;
    private final ProjectAccessHelper projectAccessHelper;

    @Override
    @Transactional(readOnly = true)
    public HttpExecutionResponse execute(UUID userId, ExecuteHttpRequest request) {
        Map<String, Object> variables = Collections.emptyMap();
        if (request.getEnvironmentId() != null) {
            Environment env = environmentRepository.findById(request.getEnvironmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Environment not found"));
            projectAccessHelper.requireMember(env.getProject().getId(), userId);
            variables = env.getVariables() != null ? env.getVariables() : Collections.emptyMap();
        }

        return sendHttpRequest(
                request.getMethod(),
                request.getUrl(),
                request.getHeaders(),
                request.getQueryParams(),
                request.getBody(),
                variables,
                request.getTimeoutMs() != null ? request.getTimeoutMs() : 30000,
                request.getFollowRedirects() == null || request.getFollowRedirects()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public HttpExecutionResponse executeSavedApi(UUID apiId, UUID userId, ExecuteSavedApiRequest request) {
        ApiEndpoint api = apiEndpointRepository.findById(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found"));
        Project project = api.getFolder().getProject();
        projectAccessHelper.requireMember(project.getId(), userId);

        ExecuteSavedApiRequest effectiveReq = request != null ? request : new ExecuteSavedApiRequest();

        Map<String, Object> variables = resolveEnvironmentVariables(project.getId(), effectiveReq.getEnvironmentId());
        return executeApiWithVariables(api, variables, effectiveReq);
    }

    @Override
    public HttpExecutionResponse executeApiWithVariables(
            ApiEndpoint api,
            Map<String, Object> runtimeVariables,
            ExecuteSavedApiRequest overrides
    ) {
        Project project = api.getFolder().getProject();
        ExecuteSavedApiRequest effectiveReq = overrides != null ? overrides : new ExecuteSavedApiRequest();
        Map<String, Object> variables = runtimeVariables != null ? runtimeVariables : Collections.emptyMap();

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

        String body = effectiveReq.getBodyOverride() != null ? effectiveReq.getBodyOverride() : api.getBody();

        return sendHttpRequest(
                api.getMethod(),
                rawUrl,
                mergedHeaders,
                mergedQueryParams,
                body,
                variables,
                effectiveReq.getTimeoutMs() != null ? effectiveReq.getTimeoutMs() : 30000,
                effectiveReq.getFollowRedirects() == null || effectiveReq.getFollowRedirects()
        );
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
            int timeoutMs,
            boolean followRedirects
    ) {
        long startNanos = System.nanoTime();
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

            if (rawHeaders != null) {
                for (Map.Entry<String, String> entry : rawHeaders.entrySet()) {
                    if (entry.getKey() == null || entry.getKey().isBlank() || entry.getValue() == null) {
                        continue;
                    }
                    String headerName = entry.getKey().trim();
                    if (RESTRICTED_HEADERS.contains(headerName.toLowerCase())) {
                        continue;
                    }
                    reqBuilder.header(headerName, interpolate(entry.getValue(), variables));
                }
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
                    .build();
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
