package com.shuklaji.apiaura.execution.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;
import java.util.UUID;

@Getter
@Setter
public class ExecuteSavedApiRequest {

    private UUID environmentId;

    private Map<String, String> headerOverrides;

    private Map<String, String> queryParamOverrides;

    private String bodyOverride;

    @Min(value = 100, message = "Timeout must be at least 100 ms")
    @Max(value = 120000, message = "Timeout must be at most 120000 ms")
    private Integer timeoutMs = 30000;

    private Boolean followRedirects = true;
}
