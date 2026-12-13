package com.shuklaji.apiaura.script.service;

import com.shuklaji.apiaura.execution.dto.response.ScriptAssertionResult;
import lombok.Builder;
import lombok.Getter;

import java.util.List;
import java.util.Map;

@Getter
@Builder
public class ScriptExecutionResult {
    private Map<String, Object> updatedVariables;
    private Map<String, String> updatedHeaders;
    private List<String> logs;
    private List<ScriptAssertionResult> assertions;
}
