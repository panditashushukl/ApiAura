package com.shuklaji.apiaura.project.service;

import com.shuklaji.apiaura.common.enums.ProjectMemberRole;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ForbiddenException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.repository.OrganizationRepository;
import com.shuklaji.apiaura.project.dto.request.AddProjectMemberRequest;
import com.shuklaji.apiaura.project.dto.request.CreateProjectRequest;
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

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProjectServiceImpl implements ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ProjectResponse> getMyProjects(UUID userId) {
        return projectRepository.findAllByMembersUserId(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ProjectResponse getById(UUID projectId, UUID userId) {
        Project project = projectRepository.findByIdAndMembersUserId(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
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

        return toResponse(saved);
    }

    @Override
    @Transactional
    public ProjectResponse update(UUID projectId, UUID userId, UpdateProjectRequest request) {
        Project project = getOwnedOrEditableProject(projectId, userId);

        if (request.getName() != null && !request.getName().isBlank()) {
            project.setName(request.getName().trim());
        }
        if (request.getDescription() != null) {
            project.setDescription(request.getDescription());
        }
        if (request.getBaseUrl() != null) {
            project.setBaseUrl(request.getBaseUrl());
        }

        return toResponse(projectRepository.save(project));
    }

    @Override
    @Transactional
    public void delete(UUID projectId, UUID userId) {
        ProjectMember member = projectMemberRepository.findByProjectIdAndUserId(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        if (member.getRole() != ProjectMemberRole.OWNER) {
            throw new ForbiddenException("Only project owners can delete this project");
        }
        projectRepository.delete(member.getProject());
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProjectMemberResponse> getMembers(UUID projectId, UUID userId) {
        ensureMember(projectId, userId);
        return projectMemberRepository.findAllByProjectId(projectId).stream()
                .map(this::toMemberResponse)
                .toList();
    }

    @Override
    @Transactional
    public ProjectMemberResponse addMember(UUID projectId, UUID currentUserId, AddProjectMemberRequest request) {
        Project project = getOwnedOrEditableProject(projectId, currentUserId);

        if (projectMemberRepository.existsByProjectIdAndUserId(projectId, request.getUserId())) {
            throw new BadRequestException("User is already a member of this project");
        }

        User targetUser = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        ProjectMember member = new ProjectMember();
        member.setProject(project);
        member.setUser(targetUser);
        member.setRole(request.getRole() != null ? request.getRole() : ProjectMemberRole.MEMBER);

        return toMemberResponse(projectMemberRepository.save(member));
    }

    @Override
    @Transactional
    public void removeMember(UUID projectId, UUID currentUserId, UUID targetUserId) {
        ProjectMember currentMember = projectMemberRepository.findByProjectIdAndUserId(projectId, currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        if (currentMember.getRole() != ProjectMemberRole.OWNER) {
            throw new ForbiddenException("Only project owners can remove members");
        }

        ProjectMember targetMember = projectMemberRepository.findByProjectIdAndUserId(projectId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Project member not found"));

        if (targetMember.getRole() == ProjectMemberRole.OWNER && currentUserId.equals(targetUserId)) {
            throw new BadRequestException("Owner cannot remove themselves from the project");
        }

        projectMemberRepository.delete(targetMember);
    }

    private void ensureMember(UUID projectId, UUID userId) {
        if (!projectMemberRepository.existsByProjectIdAndUserId(projectId, userId)) {
            throw new ResourceNotFoundException("Project not found");
        }
    }

    private Project getOwnedOrEditableProject(UUID projectId, UUID userId) {
        ProjectMember member = projectMemberRepository.findByProjectIdAndUserId(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        if (member.getRole() == ProjectMemberRole.VIEWER) {
            throw new ForbiddenException("Viewers cannot modify this project");
        }
        return member.getProject();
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
