package com.shuklaji.apiaura.project.service;

import com.shuklaji.apiaura.audit.service.AuditEventPublisher;
import com.shuklaji.apiaura.audit.util.AuditSnapshotMapper;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.enums.ProjectMemberRole;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ForbiddenException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.repository.OrganizationRepository;
import com.shuklaji.apiaura.project.dto.request.AddProjectMemberRequest;
import com.shuklaji.apiaura.project.dto.request.CreateProjectRequest;
import com.shuklaji.apiaura.project.dto.request.UpdateProjectMemberRoleRequest;
import com.shuklaji.apiaura.project.dto.request.UpdateProjectRequest;
import com.shuklaji.apiaura.project.dto.response.ProjectMemberResponse;
import com.shuklaji.apiaura.project.dto.response.ProjectResponse;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.entity.ProjectMember;
import com.shuklaji.apiaura.project.repository.ProjectMemberRepository;
import com.shuklaji.apiaura.project.repository.ProjectRepository;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProjectServiceImpl implements ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectAccessHelper projectAccessHelper;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final AuditEventPublisher auditPublisher;

    @Override
    @Transactional(readOnly = true)
    public List<ProjectResponse> getMyProjects(UUID userId) {
        List<Project> projects;
        if (SecurityUtils.isSuperAdmin()) {
            projects = projectRepository.findAll();
        } else if (SecurityUtils.isAdmin()) {
            Map<UUID, Project> deduped = new LinkedHashMap<>();
            SecurityUtils.getCurrentOrganizationId().ifPresent(orgId ->
                    projectRepository.findAllByOrganizationId(orgId).forEach(p -> deduped.put(p.getId(), p))
            );
            projectRepository.findAllByMembersUserId(userId).forEach(p -> deduped.put(p.getId(), p));
            projects = new ArrayList<>(deduped.values());
        } else {
            projects = projectRepository.findAllByMembersUserId(userId);
        }
        return projects.stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectResponse getById(UUID projectId, UUID userId) {
        Project project = projectAccessHelper.requireMember(projectId, userId);
        return toResponse(project);
    }

    @Override
    @Transactional
    public ProjectResponse create(UUID userId, CreateProjectRequest request) {
        User creator = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Organization organization = null;
        if (request.getOrganizationId() != null) {
            organization = organizationRepository.findById(request.getOrganizationId())
                    .orElseThrow(() -> new ResourceNotFoundException("Organization not found"));
        }

        Project project = new Project();
        project.setName(request.getName().trim());
        project.setDescription(request.getDescription());
        project.setBaseUrl(request.getBaseUrl());
        project.setOrganization(organization);
        project.setCreatedBy(creator);

        Project saved = projectRepository.save(project);

        ProjectMember ownerMember = new ProjectMember();
        ownerMember.setProject(saved);
        ownerMember.setUser(creator);
        ownerMember.setRole(ProjectMemberRole.OWNER);
        projectMemberRepository.save(ownerMember);

        UUID orgId = organization != null ? organization.getId() : null;
        auditPublisher.publishChange(
                orgId, saved.getId(), AuditEntityType.PROJECT, saved.getId(), saved.getName(),
                AuditAction.CREATED, userId, ProjectMemberRole.OWNER.name(),
                null, AuditSnapshotMapper.fromProject(saved)
        );

        return toResponse(saved);
    }

    @Override
    @Transactional
    public ProjectResponse update(UUID projectId, UUID userId, UpdateProjectRequest request) {
        Project project = getOwnedOrEditableProject(projectId, userId);
        var before = AuditSnapshotMapper.fromProject(project);

        if (request.getName() != null && !request.getName().isBlank()) {
            project.setName(request.getName().trim());
        }
        if (request.getDescription() != null) {
            project.setDescription(request.getDescription());
        }
        if (request.getBaseUrl() != null) {
            project.setBaseUrl(request.getBaseUrl());
        }

        Project saved = projectRepository.save(project);
        UUID orgId = saved.getOrganization() != null ? saved.getOrganization().getId() : null;
        auditPublisher.publishChange(
                orgId, saved.getId(), AuditEntityType.PROJECT, saved.getId(), saved.getName(),
                AuditAction.UPDATED, userId, before, AuditSnapshotMapper.fromProject(saved)
        );

        return toResponse(saved);
    }

    @Override
    @Transactional
    public void delete(UUID projectId, UUID userId) {
        Project project = requireProjectOwnerOrAdmin(projectId, userId, "Only project owners or admins can delete this project");
        String actorRole = resolveActorRole(projectId, userId);
        UUID orgId = project.getOrganization() != null ? project.getOrganization().getId() : null;
        var before = AuditSnapshotMapper.fromProject(project);
        String name = project.getName();

        projectRepository.delete(project);

        auditPublisher.publishChange(
                orgId, projectId, AuditEntityType.PROJECT, projectId, name,
                AuditAction.DELETED, userId, actorRole, before, null
        );
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectMemberResponse> getMembers(UUID projectId, UUID userId) {
        projectAccessHelper.requireMember(projectId, userId);
        return projectMemberRepository.findAllByProjectId(projectId).stream()
                .map(this::toMemberResponse)
                .toList();
    }

    @Override
    @Transactional
    public ProjectMemberResponse addMember(UUID projectId, UUID currentUserId, AddProjectMemberRequest request) {
        Project project = getOwnedOrEditableProject(projectId, currentUserId);
        ProjectMemberRole requestedRole = request.getRole() != null ? request.getRole() : ProjectMemberRole.MEMBER;
        boolean canManageOwners = canManageOwners(project, currentUserId);
        if (requestedRole == ProjectMemberRole.OWNER && !canManageOwners) {
            throw new ForbiddenException("Only project owners or admins can assign the OWNER role");
        }

        User targetUser;
        if (request.getUserId() != null) {
            targetUser = userRepository.findById(request.getUserId())
                    .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        } else if (request.getEmail() != null && !request.getEmail().isBlank()) {
            targetUser = userRepository.findByEmailIgnoreCase(request.getEmail().trim())
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with email: " + request.getEmail()));
        } else {
            throw new BadRequestException("Provide either userId or email");
        }

        if (projectMemberRepository.existsByProjectIdAndUserId(projectId, targetUser.getId())) {
            throw new BadRequestException("User is already a member of this project");
        }

        ProjectMember member = new ProjectMember();
        member.setProject(project);
        member.setUser(targetUser);
        member.setRole(requestedRole);

        ProjectMember savedMember = projectMemberRepository.save(member);
        UUID orgId = project.getOrganization() != null ? project.getOrganization().getId() : null;
        auditPublisher.publishChange(
                orgId, projectId, AuditEntityType.PROJECT_MEMBER, savedMember.getId(),
                targetUser.getEmail(), AuditAction.MEMBER_ADDED, currentUserId,
                resolveActorRole(projectId, currentUserId),
                null, AuditSnapshotMapper.fromProjectMember(savedMember)
        );
        return toMemberResponse(savedMember);
    }

    @Override
    @Transactional
    public ProjectMemberResponse updateMemberRole(
            UUID projectId,
            UUID currentUserId,
            UUID targetUserId,
            UpdateProjectMemberRoleRequest request
    ) {
        Project project = requireProjectOwnerOrAdmin(
                projectId,
                currentUserId,
                "Only project owners or admins can update member roles"
        );

        ProjectMember targetMember = projectMemberRepository.findByProjectIdAndUserId(projectId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Project member not found"));

        ProjectMemberRole newRole = request.getRole();
        if (targetMember.getRole() == ProjectMemberRole.OWNER && newRole != ProjectMemberRole.OWNER) {
            if (projectMemberRepository.countByProjectIdAndRole(projectId, ProjectMemberRole.OWNER) <= 1) {
                throw new BadRequestException("A project must have at least one owner");
            }
        }

        if (targetMember.getRole() == newRole) {
            return toMemberResponse(targetMember);
        }

        var before = AuditSnapshotMapper.fromProjectMember(targetMember);
        targetMember.setRole(newRole);
        ProjectMember savedMember = projectMemberRepository.save(targetMember);

        UUID orgId = project.getOrganization() != null ? project.getOrganization().getId() : null;
        auditPublisher.publishChange(
                orgId, projectId, AuditEntityType.PROJECT_MEMBER, savedMember.getId(),
                savedMember.getUser().getEmail(), AuditAction.ROLE_CHANGED, currentUserId,
                resolveActorRole(projectId, currentUserId),
                before, AuditSnapshotMapper.fromProjectMember(savedMember)
        );
        return toMemberResponse(savedMember);
    }

    @Override
    @Transactional
    public void removeMember(UUID projectId, UUID currentUserId, UUID targetUserId) {
        Project project = requireProjectOwnerOrAdmin(
                projectId,
                currentUserId,
                "Only project owners or admins can remove members"
        );

        ProjectMember targetMember = projectMemberRepository.findByProjectIdAndUserId(projectId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Project member not found"));

        if (targetMember.getRole() == ProjectMemberRole.OWNER) {
            if (currentUserId.equals(targetUserId)) {
                throw new BadRequestException("Owner cannot remove themselves from the project");
            }
            if (projectMemberRepository.countByProjectIdAndRole(projectId, ProjectMemberRole.OWNER) <= 1) {
                throw new BadRequestException("Cannot remove the last owner from the project");
            }
        }

        var before = AuditSnapshotMapper.fromProjectMember(targetMember);
        String email = targetMember.getUser().getEmail();
        UUID memberId = targetMember.getId();
        UUID orgId = project.getOrganization() != null ? project.getOrganization().getId() : null;

        projectMemberRepository.delete(targetMember);

        auditPublisher.publishChange(
                orgId, projectId, AuditEntityType.PROJECT_MEMBER, memberId,
                email, AuditAction.MEMBER_REMOVED, currentUserId,
                resolveActorRole(projectId, currentUserId), before, null
        );
    }

    private Project requireProjectOwnerOrAdmin(UUID projectId, UUID userId, String forbiddenMessage) {
        Optional<ProjectMember> member = projectMemberRepository.findByProjectIdAndUserId(projectId, userId);
        if (member.isPresent()) {
            Project project = member.get().getProject();
            if (member.get().getRole() == ProjectMemberRole.OWNER || projectAccessHelper.isOrgAdminOrSuperAdmin(project)) {
                return project;
            }
            throw new ForbiddenException(forbiddenMessage);
        }
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (projectAccessHelper.isOrgAdminOrSuperAdmin(project)) {
            return project;
        }
        throw new ResourceNotFoundException("Project not found");
    }

    private boolean canManageOwners(Project project, UUID userId) {
        if (projectAccessHelper.isOrgAdminOrSuperAdmin(project)) {
            return true;
        }
        return projectMemberRepository.findByProjectIdAndUserId(project.getId(), userId)
                .map(m -> m.getRole() == ProjectMemberRole.OWNER)
                .orElse(false);
    }

    private String resolveActorRole(UUID projectId, UUID userId) {
        return projectMemberRepository.findByProjectIdAndUserId(projectId, userId)
                .map(m -> m.getRole().name())
                .orElseGet(() -> SecurityUtils.isSuperAdmin() ? "SUPER_ADMIN" : "ADMIN");
    }

    private Project getOwnedOrEditableProject(UUID projectId, UUID userId) {
        return projectAccessHelper.requireEditor(projectId, userId);
    }

    private ProjectResponse toResponse(Project project) {
        return ProjectResponse.builder()
                .id(project.getId())
                .name(project.getName())
                .description(project.getDescription())
                .baseUrl(project.getBaseUrl())
                .organizationId(project.getOrganization() != null ? project.getOrganization().getId() : null)
                .createdBy(project.getCreatedBy() != null ? project.getCreatedBy().getId() : null)
                .createdAt(project.getCreatedAt())
                .updatedAt(project.getUpdatedAt())
                .build();
    }

    private ProjectMemberResponse toMemberResponse(ProjectMember member) {
        return ProjectMemberResponse.builder()
                .id(member.getId())
                .projectId(member.getProject().getId())
                .userId(member.getUser().getId())
                .userName(member.getUser().getName())
                .userEmail(member.getUser().getEmail())
                .role(member.getRole())
                .createdAt(member.getCreatedAt())
                .build();
    }
}
