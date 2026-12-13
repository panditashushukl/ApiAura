package com.shuklaji.apiaura.testcase.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class TestSuiteRunResponse {
    private UUID apiId;
    private String apiName;
    private int totalTests;
    private int passedTests;
    private int failedTests;
    private long totalDurationMs;
    private List<TestCaseRunResult> results;
}
