package com.shuklaji.apiaura.testcase.service;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.api.repository.ApiEndpointRepository;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import com.shuklaji.apiaura.testcase.dto.request.CreateTestCaseRequest;
import com.shuklaji.apiaura.testcase.dto.request.UpdateTestCaseRequest;
import com.shuklaji.apiaura.testcase.dto.response.TestCaseResponse;
import com.shuklaji.apiaura.testcase.entity.TestCase;
import com.shuklaji.apiaura.testcase.repository.TestCaseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TestCaseServiceImpl implements TestCaseService {

    private final TestCaseRepository testCaseRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final ProjectAccessHelper projectAccessHelper;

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

        return toResponse(testCaseRepository.save(testCase));
    }

    @Override
    @Transactional
    public TestCaseResponse update(UUID testCaseId, UUID userId, UpdateTestCaseRequest request) {
        TestCase testCase = testCaseRepository.findById(testCaseId)
                .orElseThrow(() -> new ResourceNotFoundException("Test case not found"));
        projectAccessHelper.requireEditor(testCase.getApi().getFolder().getProject().getId(), userId);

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

        return toResponse(testCaseRepository.save(testCase));
    }

    @Override
    @Transactional
    public void delete(UUID testCaseId, UUID userId) {
        TestCase testCase = testCaseRepository.findById(testCaseId)
                .orElseThrow(() -> new ResourceNotFoundException("Test case not found"));
        projectAccessHelper.requireEditor(testCase.getApi().getFolder().getProject().getId(), userId);
        testCaseRepository.delete(testCase);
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
