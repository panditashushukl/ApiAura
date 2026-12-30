package com.shuklaji.apiaura.api.service;

import com.shuklaji.apiaura.api.dto.request.CreateApiEndpointRequest;
import com.shuklaji.apiaura.api.dto.request.UpdateApiEndpointRequest;
import com.shuklaji.apiaura.api.dto.response.ApiEndpointResponse;

import java.util.List;
import java.util.UUID;

public interface ApiEndpointService {

    List<ApiEndpointResponse> getByFolder(UUID folderId, UUID userId);

    List<ApiEndpointResponse> getByProject(UUID projectId, UUID userId);

    ApiEndpointResponse getById(UUID apiId, UUID userId);

    ApiEndpointResponse create(UUID userId, CreateApiEndpointRequest request);

    ApiEndpointResponse update(UUID apiId, UUID userId, UpdateApiEndpointRequest request);

    void delete(UUID apiId, UUID userId);
}
