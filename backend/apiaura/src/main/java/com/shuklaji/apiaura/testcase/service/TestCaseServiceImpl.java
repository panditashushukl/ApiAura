package com.shuklaji.apiaura.testcase.service;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.api.repository.ApiEndpointRepository;
import com.shuklaji.apiaura.audit.service.AuditEventPublisher;
import com.shuklaji.apiaura.audit.util.AuditSnapshotMapper;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.execution.dto.request.ExecuteSavedApiRequest;
import com.shuklaji.apiaura.execution.dto.response.HttpExecutionResponse;
import com.shuklaji.apiaura.execution.service.HttpExecutionService;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import com.shuklaji.apiaura.testcase.dto.request.CreateTestCaseRequest;
import com.shuklaji.apiaura.testcase.dto.request.UpdateTestCaseRequest;
import com.shuklaji.apiaura.testcase.dto.response.TestCaseResponse;
import com.shuklaji.apiaura.testcase.dto.response.TestCaseRunResult;
import com.shuklaji.apiaura.testcase.dto.response.TestSuiteRunResponse;
import com.shuklaji.apiaura.testcase.entity.TestCase;
import com.shuklaji.apiaura.testcase.repository.TestCaseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TestCaseServiceImpl implements TestCaseService {

    private final TestCaseRepository testCaseRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final ProjectAccessHelper projectAccessHelper;
    private final HttpExecutionService httpExecutionService;
    private final ObjectMapper objectMapper;
    private final AuditEventPublisher auditPublisher;
    private final PlatformTransactionManager transactionManager;

    @Override
    @Transactional(readOnly = true)
    public List<TestCaseResponse> getByApi(UUID apiId, UUID userId) {
        ApiEndpoint api = apiEndpointRepository.findById(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found"));
        projectAccessHelper.requireMember(api.getFolder().getProject().getId(), userId);

        return testCaseRepository.findAllByApiId(apiId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public TestCaseResponse getById(UUID testCaseId, UUID userId) {
        TestCase testCase = testCaseRepository.findById(testCaseId)
                .orElseThrow(() -> new ResourceNotFoundException("Test case not found"));
        projectAccessHelper.requireMember(testCase.getApi().getFolder().getProject().getId(), userId);
        return toResponse(testCase);
    }

    @Override
    @Transactional
    public TestCaseResponse create(UUID userId, CreateTestCaseRequest request) {
        ApiEndpoint api = apiEndpointRepository.findById(request.getApiId())
                .orElseThrow(() -> new ResourceNotFoundException("API not found"));
        projectAccessHelper.requireEditor(api.getFolder().getProject().getId(), userId);

        TestCase testCase = new TestCase();
        testCase.setApi(api);
        testCase.setName(request.getName().trim());
        testCase.setDescription(request.getDescription());
        testCase.setExpectedStatus(request.getExpectedStatus());
        testCase.setAssertions(request.getAssertions());
        testCase.setInputOverrides(request.getInputOverrides());
        testCase.setEnabled(request.getEnabled() == null || request.getEnabled());

        TestCase saved = testCaseRepository.save(testCase);
        Project project = api.getFolder().getProject();
        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                project.getId(), AuditEntityType.TEST_CASE, saved.getId(), saved.getName(),
                AuditAction.CREATED, userId, null, AuditSnapshotMapper.fromTestCase(saved)
        );
        return toResponse(saved);
    }

    @Override
    @Transactional
    public TestCaseResponse update(UUID testCaseId, UUID userId, UpdateTestCaseRequest request) {
        TestCase testCase = testCaseRepository.findById(testCaseId)
                .orElseThrow(() -> new ResourceNotFoundException("Test case not found"));
        Project project = testCase.getApi().getFolder().getProject();
        projectAccessHelper.requireEditor(project.getId(), userId);
        var before = AuditSnapshotMapper.fromTestCase(testCase);

        if (request.getName() != null && !request.getName().isBlank()) {
            testCase.setName(request.getName().trim());
        }
        if (request.getDescription() != null) {
            testCase.setDescription(request.getDescription());
        }
        if (request.getExpectedStatus() != null) {
            testCase.setExpectedStatus(request.getExpectedStatus());
        }
        if (request.getAssertions() != null) {
            testCase.setAssertions(request.getAssertions());
        }
        if (request.getInputOverrides() != null) {
            testCase.setInputOverrides(request.getInputOverrides());
        }
        if (request.getEnabled() != null) {
            testCase.setEnabled(request.getEnabled());
        }

        TestCase saved = testCaseRepository.save(testCase);
        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                project.getId(), AuditEntityType.TEST_CASE, saved.getId(), saved.getName(),
                AuditAction.UPDATED, userId, before, AuditSnapshotMapper.fromTestCase(saved)
        );
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void delete(UUID testCaseId, UUID userId) {
        TestCase testCase = testCaseRepository.findById(testCaseId)
                .orElseThrow(() -> new ResourceNotFoundException("Test case not found"));
        Project project = testCase.getApi().getFolder().getProject();
        projectAccessHelper.requireEditor(project.getId(), userId);
        var before = AuditSnapshotMapper.fromTestCase(testCase);
        String name = testCase.getName();

        testCaseRepository.delete(testCase);

        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                project.getId(), AuditEntityType.TEST_CASE, testCaseId, name,
                AuditAction.DELETED, userId, before, null
        );
    }

    private record RunSnapshot(UUID apiId, String apiName, UUID projectId, UUID orgId, List<TestCase> cases) {
    }

    @Override
    public TestSuiteRunResponse runByApi(UUID apiId, UUID userId, UUID environmentId) {
        TransactionTemplate readTx = new TransactionTemplate(transactionManager);
        readTx.setReadOnly(true);

        // Release DB connection before issuing outbound HTTP test calls
        RunSnapshot snapshot = readTx.execute(status -> {
            ApiEndpoint api = apiEndpointRepository.findById(apiId)
                    .orElseThrow(() -> new ResourceNotFoundException("API not found"));
            Project project = api.getFolder().getProject();
            UUID projectId = project.getId();
            projectAccessHelper.requireMember(projectId, userId);
            UUID orgId = project.getOrganization() != null ? project.getOrganization().getId() : null;
            List<TestCase> cases = new ArrayList<>(testCaseRepository.findAllByApiIdAndEnabledTrue(apiId));
            return new RunSnapshot(api.getId(), api.getName(), projectId, orgId, cases);
        });

        List<TestCaseRunResult> results = new ArrayList<>();
        int passedCount = 0;
        int failedCount = 0;
        long totalDuration = 0L;

        for (TestCase tc : snapshot.cases()) {
            ExecuteSavedApiRequest overrides = buildOverrides(tc, environmentId);
            HttpExecutionResponse execRes = httpExecutionService.executeSavedApi(apiId, userId, overrides);
            totalDuration += execRes.getDurationMs();

            List<String> errors = evaluateAssertions(tc, execRes);
            boolean passed = errors.isEmpty();
            if (passed) passedCount++;
            else failedCount++;

            results.add(TestCaseRunResult.builder()
                    .testCaseId(tc.getId())
                    .testCaseName(tc.getName())
                    .passed(passed)
                    .expectedStatus(tc.getExpectedStatus())
                    .actualStatus(execRes.getStatusCode())
                    .durationMs(execRes.getDurationMs())
                    .assertionErrors(errors)
                    .responseBody(execRes.getBody())
                    .build());
        }

        auditPublisher.publishExecution(
                snapshot.orgId(),
                snapshot.projectId(),
                AuditEntityType.TEST_CASE,
                snapshot.apiId(),
                "Test Suite: " + snapshot.apiName(),
                userId,
                null,
                Map.of(
                        "totalTests", snapshot.cases().size(),
                        "passedTests", passedCount,
                        "failedTests", failedCount,
                        "totalDurationMs", totalDuration
                )
        );

        return TestSuiteRunResponse.builder()
                .apiId(snapshot.apiId())
                .apiName(snapshot.apiName())
                .totalTests(snapshot.cases().size())
                .passedTests(passedCount)
                .failedTests(failedCount)
                .totalDurationMs(totalDuration)
                .results(results)
                .build();
    }

    private ExecuteSavedApiRequest buildOverrides(TestCase tc, UUID environmentId) {
        ExecuteSavedApiRequest req = new ExecuteSavedApiRequest();
        req.setEnvironmentId(environmentId);
        Map<String, Object> ov = tc.getInputOverrides();
        if (ov != null) {
            if (ov.get("headers") instanceof Map<?, ?> hMap) {
                Map<String, String> headers = new HashMap<>();
                hMap.forEach((k, v) -> headers.put(String.valueOf(k), String.valueOf(v)));
                req.setHeaderOverrides(headers);
            }
            if (ov.get("queryParams") instanceof Map<?, ?> qMap) {
                Map<String, String> params = new HashMap<>();
                qMap.forEach((k, v) -> params.put(String.valueOf(k), String.valueOf(v)));
                req.setQueryParamOverrides(params);
            }
            if (ov.get("body") != null) {
                req.setBodyOverride(String.valueOf(ov.get("body")));
            }
        }
        return req;
    }

    private List<String> evaluateAssertions(TestCase tc, HttpExecutionResponse execRes) {
        List<String> errors = new ArrayList<>();
        if (!execRes.isSuccess()) {
            errors.add(execRes.getError() != null ? execRes.getError() : "HTTP request failed");
            return errors;
        }

        if (tc.getExpectedStatus() != null && !tc.getExpectedStatus().equals(execRes.getStatusCode())) {
            errors.add("Expected status " + tc.getExpectedStatus() + " but got " + execRes.getStatusCode());
        }

        if (execRes.getScriptAssertions() != null) {
            execRes.getScriptAssertions().stream()
                    .filter(a -> !a.isPassed())
                    .forEach(a -> errors.add("Script assertion '" + a.getName() + "' failed: " + a.getError()));
        }

        Map<String, Object> assertions = tc.getAssertions();
        if (assertions != null && !assertions.isEmpty() && execRes.getBody() != null) {
            try {
                JsonNode root = objectMapper.readTree(execRes.getBody());
                for (Map.Entry<String, Object> entry : assertions.entrySet()) {
                    String path = entry.getKey();
                    Object expected = entry.getValue();
                    JsonNode actual = resolvePath(root, path);
                    if (actual == null || actual.isMissingNode() || actual.isNull()) {
                        errors.add("Missing JSON field at path: " + path);
                    } else if (expected != null && !String.valueOf(expected).equals(actual.asString())) {
                        errors.add("Assertion failed at '" + path + "': expected '" + expected + "' but got '" + actual.asString() + "'");
                    }
                }
            } catch (Exception ex) {
                errors.add("Failed to parse JSON body for assertions");
            }
        }
        return errors;
    }

    private JsonNode resolvePath(JsonNode root, String path) {
        String normalized = path.startsWith("$.") ? path.substring(2) : path;
        JsonNode current = root;
        for (String seg : normalized.split("\\.")) {
            if (current == null || current.isMissingNode()) return null;
            current = current.path(seg);
        }
        return current;
    }

    private TestCaseResponse toResponse(TestCase testCase) {
        return TestCaseResponse.builder()
                .id(testCase.getId())
                .apiId(testCase.getApi().getId())
                .name(testCase.getName())
                .description(testCase.getDescription())
                .expectedStatus(testCase.getExpectedStatus())
                .assertions(testCase.getAssertions())
                .inputOverrides(testCase.getInputOverrides())
                .enabled(testCase.isEnabled())
                .createdAt(testCase.getCreatedAt())
                .updatedAt(testCase.getUpdatedAt())
                .build();
    }
}
