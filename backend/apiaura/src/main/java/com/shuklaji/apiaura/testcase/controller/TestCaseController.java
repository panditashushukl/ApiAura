package com.shuklaji.apiaura.testcase.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.testcase.dto.request.CreateTestCaseRequest;
import com.shuklaji.apiaura.testcase.dto.request.UpdateTestCaseRequest;
import com.shuklaji.apiaura.testcase.dto.response.TestCaseResponse;
import com.shuklaji.apiaura.testcase.dto.response.TestSuiteRunResponse;
import com.shuklaji.apiaura.testcase.service.TestCaseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/test-cases")
@RequiredArgsConstructor
public class TestCaseController {

    private final TestCaseService testCaseService;

    @GetMapping("/api/{apiId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<TestCaseResponse>> getByApi(@PathVariable UUID apiId) {
        return ApiResponse.success(testCaseService.getByApi(apiId, SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/{testCaseId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<TestCaseResponse> getById(@PathVariable UUID testCaseId) {
        return ApiResponse.success(testCaseService.getById(testCaseId, SecurityUtils.getCurrentUserId()));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<TestCaseResponse>> create(
            @Valid @RequestBody CreateTestCaseRequest request
    ) {
        TestCaseResponse created = testCaseService.create(SecurityUtils.getCurrentUserId(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Test case created", created));
    }

    @PatchMapping("/{testCaseId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<TestCaseResponse> update(
            @PathVariable UUID testCaseId,
            @Valid @RequestBody UpdateTestCaseRequest request
    ) {
        return ApiResponse.success(
                "Test case updated",
                testCaseService.update(testCaseId, SecurityUtils.getCurrentUserId(), request)
        );
    }

    @DeleteMapping("/{testCaseId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> delete(@PathVariable UUID testCaseId) {
        testCaseService.delete(testCaseId, SecurityUtils.getCurrentUserId());
        return ApiResponse.success("Test case deleted");
    }

    @PostMapping("/api/{apiId}/run")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<TestSuiteRunResponse> runByApi(
            @PathVariable UUID apiId,
            @RequestParam(required = false) UUID environmentId
    ) {
        return ApiResponse.success(
                testCaseService.runByApi(apiId, SecurityUtils.getCurrentUserId(), environmentId)
        );
    }
}
