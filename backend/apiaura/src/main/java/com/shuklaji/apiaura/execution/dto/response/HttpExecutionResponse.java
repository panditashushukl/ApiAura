package com.shuklaji.apiaura.execution.dto.response;

import com.shuklaji.apiaura.common.enums.HttpMethod;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
@Builder
public class HttpExecutionResponse {
    private boolean success;
    private HttpMethod method;
    private String resolvedUrl;
    private Integer statusCode;
    private String statusText;
    private Map<String, List<String>> headers;
    private String body;
    private long durationMs;
    private long sizeBytes;
    private String error;
    private List<String> scriptLogs;
    private List<ScriptAssertionResult> scriptAssertions;
}
