package com.shuklaji.apiaura.script.service;

import com.shuklaji.apiaura.script.dto.request.CreateScriptRequest;
import com.shuklaji.apiaura.script.dto.request.UpdateScriptRequest;
import com.shuklaji.apiaura.script.dto.response.ScriptResponse;

import java.util.List;
import java.util.UUID;

public interface ScriptService {

    List<ScriptResponse> getScripts(UUID projectId, UUID folderId, UUID apiId, UUID userId);

    ScriptResponse getById(UUID scriptId, UUID userId);

    ScriptResponse create(UUID userId, CreateScriptRequest request);

    ScriptResponse update(UUID scriptId, UUID userId, UpdateScriptRequest request);

    void delete(UUID scriptId, UUID userId);
}
