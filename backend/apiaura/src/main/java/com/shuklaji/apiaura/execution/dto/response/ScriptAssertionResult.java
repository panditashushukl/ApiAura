package com.shuklaji.apiaura.execution.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScriptAssertionResult {
    private String name;
    private boolean passed;
    private String error;
}
