package com.shuklaji.apiaura.execution.dto.request;

import com.shuklaji.apiaura.common.enums.HttpMethod;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;
import java.util.UUID;

@Getter
@Setter
public class ExecuteHttpRequest {

    @NotNull(message = "HTTP method is required")
    private HttpMethod method = HttpMethod.GET;

    @NotBlank(message = "URL is required")
    private String url;

    private Map<String, String> headers;

    private Map<String, String> queryParams;

    private String body;

    private Map<String, Object> authConfig;

    private UUID environmentId;

    private UUID projectId;

    @Min(value = 100, message = "Timeout must be at least 100 ms")
    @Max(value = 120000, message = "Timeout must be at most 120000 ms")
    private Integer timeoutMs = 30000;

    private Boolean followRedirects = true;
}
