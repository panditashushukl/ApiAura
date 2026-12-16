package com.shuklaji.apiaura.ai.service;

import com.shuklaji.apiaura.ai.dto.request.CreateAiSessionRequest;
import com.shuklaji.apiaura.ai.dto.response.AiActionResponse;
import com.shuklaji.apiaura.ai.dto.response.AiSessionResponse;

import java.util.List;
import java.util.UUID;

public interface AiSessionService {

    AiSessionResponse createSession(UUID projectId, UUID userId, CreateAiSessionRequest request);

    List<AiSessionResponse> listSessions(UUID projectId, UUID userId);

    AiSessionResponse getSession(UUID sessionId, UUID userId);

    void archiveSession(UUID sessionId, UUID userId);

    List<AiActionResponse> listSessionActions(UUID sessionId, UUID userId);
}
