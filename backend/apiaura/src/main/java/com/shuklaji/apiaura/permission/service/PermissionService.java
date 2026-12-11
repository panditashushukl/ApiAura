package com.shuklaji.apiaura.permission.service;

import com.shuklaji.apiaura.permission.dto.request.CreatePermissionRequest;
import com.shuklaji.apiaura.permission.dto.request.UpdatePermissionRequest;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;

import java.util.List;
import java.util.UUID;

/**
 * Modular service contract for managing platform permission catalog entries.
 */
public interface PermissionService {

    PermissionResponse create(CreatePermissionRequest request);

    PermissionResponse getById(UUID permissionId);

    List<PermissionResponse> getAll(String resource, String search);

    List<PermissionResponse> getByResource(String resource);

    PermissionResponse update(UUID permissionId, UpdatePermissionRequest request);

    void delete(UUID permissionId);
}
