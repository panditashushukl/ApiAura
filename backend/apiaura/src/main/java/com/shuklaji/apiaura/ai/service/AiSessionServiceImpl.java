package com.shuklaji.apiaura.ai.service;

import com.shuklaji.apiaura.ai.dto.request.CreateAiSessionRequest;
import com.shuklaji.apiaura.ai.dto.response.AiActionResponse;
import com.shuklaji.apiaura.ai.dto.response.AiMessageResponse;
import com.shuklaji.apiaura.ai.dto.response.AiSessionResponse;
import com.shuklaji.apiaura.ai.entity.AiAction;
import com.shuklaji.apiaura.ai.entity.AiChatSession;
import com.shuklaji.apiaura.ai.entity.AiMessage;
import com.shuklaji.apiaura.ai.enums.AiSessionStatus;
import com.shuklaji.apiaura.ai.repository.AiActionRepository;
import com.shuklaji.apiaura.ai.repository.AiChatSessionRepository;
import com.shuklaji.apiaura.ai.repository.AiMessageRepository;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.environment.entity.Environment;
import com.shuklaji.apiaura.environment.repository.EnvironmentRepository;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AiSessionServiceImpl implements AiSessionService {

    private final AiChatSessionRepository sessionRepository;
    private final AiMessageRepository messageRepository;
    private final AiActionRepository actionRepository;
    private final ProjectAccessHelper projectAccessHelper;
    private final EnvironmentRepository environmentRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public AiSessionResponse createSession(UUID projectId, UUID userId, CreateAiSessionRequest request) {
        Project project = projectAccessHelper.requireMember(projectId, userId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Environment env = null;
        if (request != null && request.getEnvironmentId() != null) {
            env = environmentRepository.findById(request.getEnvironmentId())
                    .orElseThrow(() -> new ResourceNotFoundException("Environment not found"));
            if (!env.getProject().getId().equals(projectId)) {
                throw new BadRequestException("Environment does not belong to the selected project");
            }
        }

        String rawTitle = request != null && request.getTitle() != null && !request.getTitle().isBlank()
                ? request.getTitle().trim()
                : "AI Assistant Session";

        AiChatSession session = new AiChatSession();
        session.setProject(project);
        session.setUser(user);
        session.setEnvironment(env);
        session.setThreadId(UUID.randomUUID().toString());
        session.setTitle(rawTitle.length() > 200 ? rawTitle.substring(0, 200) : rawTitle);
        session.setStatus(AiSessionStatus.ACTIVE);

        AiChatSession saved = sessionRepository.save(session);
        return toSessionResponse(saved, List.of(), List.of());
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiSessionResponse> listSessions(UUID projectId, UUID userId) {
        projectAccessHelper.requireMember(projectId, userId);
        return sessionRepository
                .findAllByProjectIdAndUserIdAndStatusNotOrderByUpdatedAtDesc(
                        projectId, userId, AiSessionStatus.ARCHIVED
                )
                .stream()
                .map(s -> toSessionResponse(s, List.of(), List.of()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AiSessionResponse getSession(UUID sessionId, UUID userId) {
        AiChatSession session = requireOwnedSession(sessionId, userId);
        List<AiMessageResponse> messages = messageRepository.findAllBySessionIdOrderByCreatedAtAsc(sessionId)
                .stream()
                .map(AiSessionServiceImpl::toMessageResponse)
                .toList();
        List<AiActionResponse> actions = actionRepository.findAllBySessionIdOrderByCreatedAtDesc(sessionId)
                .stream()
                .map(AiSessionServiceImpl::toActionResponse)
                .toList();
        return toSessionResponse(session, messages, actions);
    }

    @Override
    @Transactional
    public void archiveSession(UUID sessionId, UUID userId) {
        AiChatSession session = requireOwnedSession(sessionId, userId);
        session.setStatus(AiSessionStatus.ARCHIVED);
        sessionRepository.save(session);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AiActionResponse> listSessionActions(UUID sessionId, UUID userId) {
        requireOwnedSession(sessionId, userId);
        return actionRepository.findAllBySessionIdOrderByCreatedAtDesc(sessionId)
                .stream()
                .map(AiSessionServiceImpl::toActionResponse)
                .toList();
    }

    public AiChatSession requireOwnedSession(UUID sessionId, UUID userId) {
        AiChatSession session = sessionRepository.findByIdAndUserId(sessionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("AI session not found"));
        if (session.getStatus() == AiSessionStatus.ARCHIVED) {
            throw new ResourceNotFoundException("AI session has been archived");
        }
        projectAccessHelper.requireMember(session.getProject().getId(), userId);
        return session;
    }

    public static AiSessionResponse toSessionResponse(
            AiChatSession s,
            List<AiMessageResponse> messages,
            List<AiActionResponse> actions
    ) {
        return AiSessionResponse.builder()
                .id(s.getId())
                .projectId(s.getProject().getId())
                .environmentId(s.getEnvironment() != null ? s.getEnvironment().getId() : null)
                .title(s.getTitle())
                .status(s.getStatus())
                .createdAt(s.getCreatedAt())
                .updatedAt(s.getUpdatedAt())
                .messages(messages)
                .actions(actions)
                .build();
    }

    public static AiMessageResponse toMessageResponse(AiMessage m) {
        return AiMessageResponse.builder()
                .id(m.getId())
                .sessionId(m.getSession().getId())
                .role(m.getRole())
                .content(m.getContent())
                .model(m.getModel())
                .tokenCount(m.getTokenCount())
                .toolCalls(m.getToolCalls())
                .traceId(m.getTraceId())
                .createdAt(m.getCreatedAt())
                .build();
    }

    public static AiActionResponse toActionResponse(AiAction a) {
        return AiActionResponse.builder()
                .id(a.getId())
                .sessionId(a.getSession().getId())
                .messageId(a.getMessage() != null ? a.getMessage().getId() : null)
                .projectId(a.getProject().getId())
                .toolName(a.getToolName())
                .toolCallId(a.getToolCallId())
                .resourceType(a.getResourceType())
                .resourceId(a.getResourceId())
                .actionPayload(a.getActionPayload())
                .riskLevel(a.getRiskLevel())
                .status(a.getStatus())
                .confirmationRequired(a.isConfirmationRequired())
                .confirmed(a.getConfirmed())
                .confirmedBy(a.getConfirmedBy())
                .confirmedAt(a.getConfirmedAt())
                .result(a.getResult())
                .errorMessage(a.getErrorMessage())
                .executedAt(a.getExecutedAt())
                .createdAt(a.getCreatedAt())
                .build();
    }
}
