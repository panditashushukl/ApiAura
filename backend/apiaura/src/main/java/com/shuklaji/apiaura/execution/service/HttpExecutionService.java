package com.shuklaji.apiaura.execution.service;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.execution.dto.request.ExecuteHttpRequest;
import com.shuklaji.apiaura.execution.dto.request.ExecuteSavedApiRequest;
import com.shuklaji.apiaura.execution.dto.response.HttpExecutionResponse;

import java.util.Map;
import java.util.UUID;

public interface HttpExecutionService {

    HttpExecutionResponse execute(UUID userId, ExecuteHttpRequest request);

    HttpExecutionResponse executeSavedApi(UUID apiId, UUID userId, ExecuteSavedApiRequest request);

    HttpExecutionResponse executeApiWithVariables(
            ApiEndpoint api,
            Map<String, Object> runtimeVariables,
            ExecuteSavedApiRequest overrides
    );
}
