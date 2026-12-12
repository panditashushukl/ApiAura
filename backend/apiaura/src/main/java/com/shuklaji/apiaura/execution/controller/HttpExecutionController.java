package com.shuklaji.apiaura.execution.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.execution.dto.request.ExecuteHttpRequest;
import com.shuklaji.apiaura.execution.dto.request.ExecuteSavedApiRequest;
import com.shuklaji.apiaura.execution.dto.response.HttpExecutionResponse;
import com.shuklaji.apiaura.execution.service.HttpExecutionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/executions")
@RequiredArgsConstructor
public class HttpExecutionController {

    private final HttpExecutionService httpExecutionService;

    @PostMapping("/send")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<HttpExecutionResponse> execute(
            @Valid @RequestBody ExecuteHttpRequest request
    ) {
        return ApiResponse.success(
                httpExecutionService.execute(SecurityUtils.getCurrentUserId(), request)
        );
    }

    @PostMapping("/apis/{apiId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<HttpExecutionResponse> executeSavedApi(
            @PathVariable UUID apiId,
            @Valid @RequestBody(required = false) ExecuteSavedApiRequest request
    ) {
        return ApiResponse.success(
                httpExecutionService.executeSavedApi(apiId, SecurityUtils.getCurrentUserId(), request)
        );
    }
}
