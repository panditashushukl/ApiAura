package com.shuklaji.apiaura.ai.controller;

import com.shuklaji.apiaura.ai.dto.request.ConfirmAiActionRequest;
import com.shuklaji.apiaura.ai.dto.request.CreateAiSessionRequest;
import com.shuklaji.apiaura.ai.dto.request.SendAiMessageRequest;
import com.shuklaji.apiaura.ai.dto.response.AiActionResponse;
import com.shuklaji.apiaura.ai.dto.response.AiChatTurnResponse;
import com.shuklaji.apiaura.ai.dto.response.AiSessionResponse;
import com.shuklaji.apiaura.ai.service.AiOrchestrationService;
import com.shuklaji.apiaura.ai.service.AiSessionService;
import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/ai")
@RequiredArgsConstructor
public class AiChatController {

    private final AiSessionService aiSessionService;
    private final AiOrchestrationService aiOrchestrationService;

    @PostMapping("/projects/{projectId}/sessions")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<AiSessionResponse>> createSession(
            @PathVariable UUID projectId,
            @Valid @RequestBody(required = false) CreateAiSessionRequest request
    ) {
        AiSessionResponse created = aiSessionService.createSession(
                projectId, SecurityUtils.getCurrentUserId(), request
        );
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("AI session created", created));
    }

    @GetMapping("/projects/{projectId}/sessions")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<AiSessionResponse>> listSessions(@PathVariable UUID projectId) {
        return ApiResponse.success(
                aiSessionService.listSessions(projectId, SecurityUtils.getCurrentUserId())
        );
    }

    @GetMapping("/sessions/{sessionId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<AiSessionResponse> getSession(@PathVariable UUID sessionId) {
        return ApiResponse.success(
                aiSessionService.getSession(sessionId, SecurityUtils.getCurrentUserId())
        );
    }

    @DeleteMapping("/sessions/{sessionId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> archiveSession(@PathVariable UUID sessionId) {
        aiSessionService.archiveSession(sessionId, SecurityUtils.getCurrentUserId());
        return ApiResponse.success("AI session archived");
    }

    @GetMapping("/sessions/{sessionId}/actions")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<AiActionResponse>> listSessionActions(@PathVariable UUID sessionId) {
        return ApiResponse.success(
                aiSessionService.listSessionActions(sessionId, SecurityUtils.getCurrentUserId())
        );
    }

    @PostMapping("/sessions/{sessionId}/messages")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<AiChatTurnResponse> sendMessage(
            @PathVariable UUID sessionId,
            @Valid @RequestBody SendAiMessageRequest request
    ) {
        return ApiResponse.success(
                aiOrchestrationService.sendMessage(sessionId, SecurityUtils.getCurrentUserId(), request)
        );
    }

    @PostMapping(
            value = "/sessions/{sessionId}/messages/stream",
            produces = {MediaType.TEXT_EVENT_STREAM_VALUE, MediaType.APPLICATION_JSON_VALUE}
    )
    @PreAuthorize("isAuthenticated()")
    public SseEmitter streamMessage(
            @PathVariable UUID sessionId,
            @Valid @RequestBody SendAiMessageRequest request
    ) {
        return aiOrchestrationService.streamMessage(sessionId, SecurityUtils.getCurrentUserId(), request);
    }

    @PostMapping("/actions/{actionId}/confirm")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<AiChatTurnResponse> confirmAction(
            @PathVariable UUID actionId,
            @Valid @RequestBody(required = false) ConfirmAiActionRequest request
    ) {
        return ApiResponse.success(
                aiOrchestrationService.confirmAction(actionId, SecurityUtils.getCurrentUserId(), request)
        );
    }

    @PostMapping("/actions/{actionId}/reject")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<AiChatTurnResponse> rejectAction(
            @PathVariable UUID actionId,
            @Valid @RequestBody(required = false) ConfirmAiActionRequest request
    ) {
        return ApiResponse.success(
                aiOrchestrationService.rejectAction(actionId, SecurityUtils.getCurrentUserId(), request)
        );
    }
}
