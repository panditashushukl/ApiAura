package com.shuklaji.apiaura.audit.service;

import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.common.security.UserPrincipal;
import com.shuklaji.apiaura.project.entity.ProjectMember;
import com.shuklaji.apiaura.project.repository.ProjectMemberRepository;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Optional;
import java.util.UUID;

/**
 * Resolves the acting user, their project role at the moment of mutation, and HTTP request metadata.
 */
@Component
@RequiredArgsConstructor
public class AuditActorResolver {

    private static final String MDC_TRACE_ID = "traceId";

    private final UserRepository userRepository;
    private final ProjectMemberRepository projectMemberRepository;

    public ActorContext resolve(UUID explicitActorId, UUID projectId, String explicitRole) {
        UUID actorId = explicitActorId;
        String actorName = null;
        String actorEmail = null;

        Optional<UserPrincipal> principalOpt = SecurityUtils.getCurrentPrincipal();
        if (principalOpt.isPresent()) {
            UserPrincipal principal = principalOpt.get();
            if (actorId == null) {
                actorId = principal.getUserId();
            }
            actorEmail = principal.getEmail();
        }

        if (actorId != null) {
            Optional<User> userOpt = userRepository.findById(actorId);
            if (userOpt.isPresent()) {
                actorName = userOpt.get().getName();
                actorEmail = userOpt.get().getEmail();
            }
        }

        String role = explicitRole;
        if (role == null || role.isBlank()) {
            if (actorId != null && projectId != null) {
                role = projectMemberRepository.findByProjectIdAndUserId(projectId, actorId)
                        .map(ProjectMember::getRole)
                        .map(Enum::name)
                        .orElseGet(() -> SecurityUtils.isSuperAdmin() ? "SUPER_ADMIN" : "SYSTEM");
            } else {
                role = SecurityUtils.isSuperAdmin() ? "SUPER_ADMIN" : "SYSTEM";
            }
        }

        String traceId = MDC.get(MDC_TRACE_ID);
        String ipAddress = null;
        String userAgent = null;

        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            HttpServletRequest req = attrs.getRequest();
            String forwarded = req.getHeader("X-Forwarded-For");
            ipAddress = (forwarded != null && !forwarded.isBlank())
                    ? forwarded.split(",")[0].trim()
                    : req.getRemoteAddr();
            String ua = req.getHeader("User-Agent");
            userAgent = (ua != null && ua.length() > 300) ? ua.substring(0, 300) : ua;
        }

        return new ActorContext(actorId, actorName, actorEmail, role, traceId, ipAddress, userAgent);
    }

    public record ActorContext(
            UUID actorId,
            String actorName,
            String actorEmail,
            String actorRole,
            String traceId,
            String ipAddress,
            String userAgent
    ) {
    }
}
