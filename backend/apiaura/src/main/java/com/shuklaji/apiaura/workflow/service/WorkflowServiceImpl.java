package com.shuklaji.apiaura.workflow.service;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.api.repository.ApiEndpointRepository;
import com.shuklaji.apiaura.audit.service.AuditEventPublisher;
import com.shuklaji.apiaura.audit.util.AuditSnapshotMapper;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.environment.entity.Environment;
import com.shuklaji.apiaura.environment.repository.EnvironmentRepository;
import com.shuklaji.apiaura.execution.dto.request.ExecuteSavedApiRequest;
import com.shuklaji.apiaura.execution.dto.response.HttpExecutionResponse;
import com.shuklaji.apiaura.execution.service.HttpExecutionService;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import com.shuklaji.apiaura.workflow.dto.request.CreateWorkflowRequest;
import com.shuklaji.apiaura.workflow.dto.request.ExecuteWorkflowRequest;
import com.shuklaji.apiaura.workflow.dto.request.UpdateWorkflowRequest;
import com.shuklaji.apiaura.workflow.dto.request.WorkflowStepRequest;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowExecutionResponse;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowResponse;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowStepExecutionResult;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowStepResponse;
import com.shuklaji.apiaura.workflow.entity.Workflow;
import com.shuklaji.apiaura.workflow.entity.WorkflowStep;
import com.shuklaji.apiaura.workflow.repository.WorkflowRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WorkflowServiceImpl implements WorkflowService {

    private final WorkflowRepository workflowRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final EnvironmentRepository environmentRepository;
    private final UserRepository userRepository;
    private final ProjectAccessHelper projectAccessHelper;
    private final HttpExecutionService httpExecutionService;
    private final ObjectMapper objectMapper;
    private final AuditEventPublisher auditPublisher;

    @Override
    @Transactional(readOnly = true)
    public List<WorkflowResponse> getByProject(UUID projectId, UUID userId) {
        projectAccessHelper.requireMember(projectId, userId);
        return workflowRepository.findAllByProjectIdOrderByCreatedAtDesc(projectId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public WorkflowResponse getById(UUID workflowId, UUID userId) {
        Workflow workflow = workflowRepository.findById(workflowId)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow not found"));
        projectAccessHelper.requireMember(workflow.getProject().getId(), userId);
        return toResponse(workflow);
    }

    @Override
    @Transactional
    public WorkflowResponse create(UUID userId, CreateWorkflowRequest request) {
        Project project = projectAccessHelper.requireEditor(request.getProjectId(), userId);
        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Workflow workflow = new Workflow();
        workflow.setProject(project);
        workflow.setCreatedBy(creator);
        workflow.setName(request.getName().trim());
        workflow.setDescription(request.getDescription());
        workflow.setStopOnFailure(request.getStopOnFailure() == null || request.getStopOnFailure());
        workflow.setEnvironment(resolveProjectEnvironment(project.getId(), request.getEnvironmentId()));

        if (request.getSteps() != null) {
            applySteps(workflow, project.getId(), request.getSteps());
        }

        Workflow saved = workflowRepository.save(workflow);
        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                project.getId(), AuditEntityType.WORKFLOW, saved.getId(), saved.getName(),
                AuditAction.CREATED, userId, null, AuditSnapshotMapper.fromWorkflow(saved)
        );
        return toResponse(saved);
    }

    @Override
    @Transactional
    public WorkflowResponse update(UUID workflowId, UUID userId, UpdateWorkflowRequest request) {
        Workflow workflow = workflowRepository.findById(workflowId)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow not found"));
        Project project = workflow.getProject();
        UUID projectId = project.getId();
        projectAccessHelper.requireEditor(projectId, userId);
        var before = AuditSnapshotMapper.fromWorkflow(workflow);

        if (request.getName() != null && !request.getName().isBlank()) {
            workflow.setName(request.getName().trim());
        }
        if (request.getDescription() != null) {
            workflow.setDescription(request.getDescription());
        }
        if (request.getStopOnFailure() != null) {
            workflow.setStopOnFailure(request.getStopOnFailure());
        }
        if (request.getEnvironmentId() != null) {
            workflow.setEnvironment(resolveProjectEnvironment(projectId, request.getEnvironmentId()));
        }
        if (request.getSteps() != null) {
            workflow.getSteps().clear();
            applySteps(workflow, projectId, request.getSteps());
        }

        Workflow saved = workflowRepository.save(workflow);
        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                projectId, AuditEntityType.WORKFLOW, saved.getId(), saved.getName(),
                AuditAction.UPDATED, userId, before, AuditSnapshotMapper.fromWorkflow(saved)
        );
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void delete(UUID workflowId, UUID userId) {
        Workflow workflow = workflowRepository.findById(workflowId)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow not found"));
        Project project = workflow.getProject();
        projectAccessHelper.requireEditor(project.getId(), userId);
        var before = AuditSnapshotMapper.fromWorkflow(workflow);
        String name = workflow.getName();

        workflowRepository.delete(workflow);

        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                project.getId(), AuditEntityType.WORKFLOW, workflowId, name,
                AuditAction.DELETED, userId, before, null
        );
    }

    @Override
    @Transactional(readOnly = true)
    public WorkflowExecutionResponse execute(UUID workflowId, UUID userId, ExecuteWorkflowRequest request) {
        Workflow workflow = workflowRepository.findById(workflowId)
                .orElseThrow(() -> new ResourceNotFoundException("Workflow not found"));
        UUID projectId = workflow.getProject().getId();
        projectAccessHelper.requireMember(projectId, userId);

        ExecuteWorkflowRequest effectiveReq = request != null ? request : new ExecuteWorkflowRequest();
        boolean stopOnFailure = effectiveReq.getStopOnFailure() != null
                ? effectiveReq.getStopOnFailure()
                : workflow.isStopOnFailure();

        Map<String, Object> runtimeVariables = new LinkedHashMap<>(
                resolveInitialVariables(projectId, effectiveReq.getEnvironmentId(), workflow.getEnvironment())
        );

        List<WorkflowStep> enabledSteps = workflow.getSteps().stream()
                .filter(WorkflowStep::isEnabled)
                .sorted(Comparator.comparingInt(WorkflowStep::getStepOrder))
                .toList();

        List<WorkflowStepExecutionResult> results = new ArrayList<>();
        int passedCount = 0;
        int failedCount = 0;
        long totalDurationMs = 0L;

        for (WorkflowStep step : enabledSteps) {
            if (step.getDelayMs() != null && step.getDelayMs() > 0) {
                try {
                    Thread.sleep(Math.min(step.getDelayMs(), 10000));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

            ExecuteSavedApiRequest overrides = new ExecuteSavedApiRequest();
            overrides.setHeaderOverrides(toStringMap(step.getHeaderOverrides()));
            overrides.setQueryParamOverrides(toStringMap(step.getQueryParamOverrides()));
            overrides.setBodyOverride(step.getBodyOverride());

            HttpExecutionResponse execRes = httpExecutionService.executeApiWithVariables(
                    step.getApi(),
                    runtimeVariables,
                    overrides
            );
            totalDurationMs += execRes.getDurationMs();

            boolean passed = evaluateStepSuccess(execRes, step.getExpectedStatus());
            Map<String, Object> newlyExtracted = extractVariablesFromBody(
                    execRes.getBody(),
                    step.getExtractVariables(),
                    runtimeVariables
            );

            String error = execRes.getError();
            if (!passed && error == null && step.getExpectedStatus() != null) {
                error = "Expected status " + step.getExpectedStatus() + " but got " + execRes.getStatusCode();
            }

            if (passed) {
                passedCount++;
            } else {
                failedCount++;
            }

            results.add(WorkflowStepExecutionResult.builder()
                    .stepId(step.getId())
                    .stepOrder(step.getStepOrder())
                    .apiId(step.getApi().getId())
                    .apiName(step.getApi().getName())
                    .method(execRes.getMethod())
                    .resolvedUrl(execRes.getResolvedUrl())
                    .passed(passed)
                    .statusCode(execRes.getStatusCode())
                    .expectedStatus(step.getExpectedStatus())
                    .durationMs(execRes.getDurationMs())
                    .sizeBytes(execRes.getSizeBytes())
                    .extractedVariables(newlyExtracted)
                    .responseBody(execRes.getBody())
                    .error(error)
                    .build());

            if (!passed && !step.isContinueOnError() && stopOnFailure) {
                break;
            }
        }

        Project project = workflow.getProject();
        auditPublisher.publishExecution(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                projectId, AuditEntityType.WORKFLOW, workflow.getId(), workflow.getName(),
                userId, null,
                Map.of(
                        "success", failedCount == 0,
                        "totalSteps", enabledSteps.size(),
                        "executedSteps", results.size(),
                        "passedSteps", passedCount,
                        "failedSteps", failedCount,
                        "totalDurationMs", totalDurationMs
                )
        );

        return WorkflowExecutionResponse.builder()
                .workflowId(workflow.getId())
                .workflowName(workflow.getName())
                .success(failedCount == 0)
                .totalSteps(enabledSteps.size())
                .executedSteps(results.size())
                .passedSteps(passedCount)
                .failedSteps(failedCount)
                .totalDurationMs(totalDurationMs)
                .finalVariables(runtimeVariables)
                .stepResults(results)
                .build();
    }

    private Environment resolveProjectEnvironment(UUID projectId, UUID environmentId) {
        if (environmentId == null) {
            return null;
        }
        Environment env = environmentRepository.findById(environmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Environment not found"));
        if (!env.getProject().getId().equals(projectId)) {
            throw new BadRequestException("Environment must belong to the same project");
        }
        return env;
    }

    private Map<String, Object> resolveInitialVariables(
            UUID projectId,
            UUID overrideEnvId,
            Environment workflowDefaultEnv
    ) {
        if (overrideEnvId != null) {
            Environment env = resolveProjectEnvironment(projectId, overrideEnvId);
            return env.getVariables() != null ? env.getVariables() : Map.of();
        }
        if (workflowDefaultEnv != null && workflowDefaultEnv.getVariables() != null) {
            return workflowDefaultEnv.getVariables();
        }
        return environmentRepository.findByProjectIdAndIsDefaultTrue(projectId)
                .map(Environment::getVariables)
                .orElse(Map.of());
    }

    private void applySteps(Workflow workflow, UUID projectId, List<WorkflowStepRequest> stepRequests) {
        for (int i = 0; i < stepRequests.size(); i++) {
            WorkflowStepRequest req = stepRequests.get(i);
            ApiEndpoint api = apiEndpointRepository.findById(req.getApiId())
                    .orElseThrow(() -> new ResourceNotFoundException("API not found: " + req.getApiId()));
            if (!api.getFolder().getProject().getId().equals(projectId)) {
                throw new BadRequestException("All workflow step APIs must belong to the workflow project");
            }

            WorkflowStep step = new WorkflowStep();
            step.setWorkflow(workflow);
            step.setApi(api);
            step.setStepOrder(req.getStepOrder() != null ? req.getStepOrder() : i);
            step.setEnabled(req.getEnabled() == null || req.getEnabled());
            step.setDelayMs(req.getDelayMs() != null ? req.getDelayMs() : 0);
            step.setExpectedStatus(req.getExpectedStatus());
            step.setExtractVariables(req.getExtractVariables());
            step.setHeaderOverrides(req.getHeaderOverrides());
            step.setQueryParamOverrides(req.getQueryParamOverrides());
            step.setBodyOverride(req.getBodyOverride());
            step.setContinueOnError(Boolean.TRUE.equals(req.getContinueOnError()));
            workflow.getSteps().add(step);
        }
    }

    private boolean evaluateStepSuccess(HttpExecutionResponse execRes, Integer expectedStatus) {
        if (!execRes.isSuccess() || execRes.getStatusCode() == null) {
            return false;
        }
        if (expectedStatus != null) {
            return expectedStatus.equals(execRes.getStatusCode());
        }
        return execRes.getStatusCode() >= 200 && execRes.getStatusCode() < 400;
    }

    private Map<String, Object> extractVariablesFromBody(
            String body,
            Map<String, Object> extractRules,
            Map<String, Object> runtimeVariables
    ) {
        Map<String, Object> extracted = new LinkedHashMap<>();
        if (body == null || body.isBlank() || extractRules == null || extractRules.isEmpty()) {
            return extracted;
        }

        try {
            JsonNode root = objectMapper.readTree(body);
            for (Map.Entry<String, Object> rule : extractRules.entrySet()) {
                if (rule.getKey() == null || rule.getKey().isBlank() || rule.getValue() == null) {
                    continue;
                }
                String varName = rule.getKey().trim();
                String path = String.valueOf(rule.getValue()).trim();
                JsonNode resolved = resolveJsonPath(root, path);
                if (resolved != null && !resolved.isMissingNode() && !resolved.isNull()) {
                    Object value = resolved.isValueNode() ? resolved.asString() : resolved.toString();
                    runtimeVariables.put(varName, value);
                    extracted.put(varName, value);
                }
            }
        } catch (Exception ignored) {
            // Non-JSON response body; skip extraction cleanly
        }
        return extracted;
    }

    private JsonNode resolveJsonPath(JsonNode root, String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        String normalized = path.startsWith("$.") ? path.substring(2) : path;
        String[] segments = normalized.split("\\.");
        JsonNode current = root;
        for (String segment : segments) {
            if (current == null || current.isMissingNode()) {
                return null;
            }
            int bracketIdx = segment.indexOf('[');
            if (bracketIdx >= 0 && segment.endsWith("]")) {
                String fieldName = segment.substring(0, bracketIdx);
                String indexStr = segment.substring(bracketIdx + 1, segment.length() - 1);
                if (!fieldName.isEmpty()) {
                    current = current.path(fieldName);
                }
                try {
                    int idx = Integer.parseInt(indexStr);
                    current = current.path(idx);
                } catch (NumberFormatException ex) {
                    return null;
                }
            } else {
                current = current.path(segment);
            }
        }
        return current;
    }

    private Map<String, String> toStringMap(Map<String, Object> source) {
        Map<String, String> out = new HashMap<>();
        if (source != null) {
            source.forEach((k, v) -> {
                if (k != null && v != null) {
                    out.put(k, String.valueOf(v));
                }
            });
        }
        return out;
    }

    private WorkflowResponse toResponse(Workflow workflow) {
        List<WorkflowStepResponse> stepResponses = workflow.getSteps().stream()
                .sorted(Comparator.comparingInt(WorkflowStep::getStepOrder))
                .map(s -> WorkflowStepResponse.builder()
                        .id(s.getId())
                        .apiId(s.getApi().getId())
                        .apiName(s.getApi().getName())
                        .apiMethod(s.getApi().getMethod())
                        .apiUrl(s.getApi().getUrl())
                        .stepOrder(s.getStepOrder())
                        .enabled(s.isEnabled())
                        .delayMs(s.getDelayMs())
                        .expectedStatus(s.getExpectedStatus())
                        .extractVariables(s.getExtractVariables())
                        .headerOverrides(s.getHeaderOverrides())
                        .queryParamOverrides(s.getQueryParamOverrides())
                        .bodyOverride(s.getBodyOverride())
                        .continueOnError(s.isContinueOnError())
                        .build())
                .toList();

        return WorkflowResponse.builder()
                .id(workflow.getId())
                .projectId(workflow.getProject().getId())
                .environmentId(workflow.getEnvironment() != null ? workflow.getEnvironment().getId() : null)
                .name(workflow.getName())
                .description(workflow.getDescription())
                .stopOnFailure(workflow.isStopOnFailure())
                .createdBy(workflow.getCreatedBy() != null ? workflow.getCreatedBy().getId() : null)
                .steps(stepResponses)
                .createdAt(workflow.getCreatedAt())
                .updatedAt(workflow.getUpdatedAt())
                .build();
    }
}
