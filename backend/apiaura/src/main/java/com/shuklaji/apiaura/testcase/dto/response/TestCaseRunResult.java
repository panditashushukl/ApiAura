package com.shuklaji.apiaura.testcase.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class TestCaseRunResult {
    private UUID testCaseId;
    private String testCaseName;
    private boolean passed;
    private Integer expectedStatus;
    private Integer actualStatus;
    private long durationMs;
    private List<String> assertionErrors;
    private String responseBody;
}
