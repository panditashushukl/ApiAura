package com.shuklaji.apiaura.environment.service;

import com.shuklaji.apiaura.environment.dto.request.CreateEnvironmentRequest;
import com.shuklaji.apiaura.environment.dto.request.UpdateEnvironmentRequest;
import com.shuklaji.apiaura.environment.dto.response.EnvironmentResponse;

import java.util.List;
import java.util.UUID;

public interface EnvironmentService {

    List<EnvironmentResponse> getByProject(UUID projectId, UUID userId);

    EnvironmentResponse getById(UUID environmentId, UUID userId);

    EnvironmentResponse create(UUID userId, CreateEnvironmentRequest request);

    EnvironmentResponse update(UUID environmentId, UUID userId, UpdateEnvironmentRequest request);

    void delete(UUID environmentId, UUID userId);
}
