package com.shuklaji.apiaura.testcase.service;

import com.shuklaji.apiaura.testcase.dto.request.CreateTestCaseRequest;
import com.shuklaji.apiaura.testcase.dto.request.UpdateTestCaseRequest;
import com.shuklaji.apiaura.testcase.dto.response.TestCaseResponse;
import com.shuklaji.apiaura.testcase.dto.response.TestSuiteRunResponse;

import java.util.List;
import java.util.UUID;

public interface TestCaseService {

    List<TestCaseResponse> getByApi(UUID apiId, UUID userId);

    TestCaseResponse getById(UUID testCaseId, UUID userId);

    TestCaseResponse create(UUID userId, CreateTestCaseRequest request);

    TestCaseResponse update(UUID testCaseId, UUID userId, UpdateTestCaseRequest request);

    void delete(UUID testCaseId, UUID userId);

    TestSuiteRunResponse runByApi(UUID apiId, UUID userId, UUID environmentId);
}
