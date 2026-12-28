package com.shuklaji.apiaura.project.service;

import com.shuklaji.apiaura.common.enums.ProjectMemberRole;
import com.shuklaji.apiaura.common.exception.ForbiddenException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.entity.ProjectMember;
import com.shuklaji.apiaura.project.repository.ProjectMemberRepository;
import com.shuklaji.apiaura.project.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class ProjectAccessHelper {

    private final ProjectMemberRepository projectMemberRepository;
    private final ProjectRepository projectRepository;

    public Project requireMember(UUID projectId, UUID userId) {
        Optional<ProjectMember> member = projectMemberRepository.findByProjectIdAndUserId(projectId, userId);
        if (member.isPresent()) {
            return member.get().getProject();
        }
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (isOrgAdminOrSuperAdmin(project)) {
            return project;
        }
        throw new ResourceNotFoundException("Project not found");
    }

    public Project requireEditor(UUID projectId, UUID userId) {
        Optional<ProjectMember> member = projectMemberRepository.findByProjectIdAndUserId(projectId, userId);
        if (member.isPresent()) {
            if (member.get().getRole() == ProjectMemberRole.VIEWER) {
                throw new ForbiddenException("Viewers cannot modify resources in this project");
            }
            return member.get().getProject();
        }
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        if (isOrgAdminOrSuperAdmin(project)) {
            return project;
        }
        throw new ResourceNotFoundException("Project not found");
    }

    public boolean isOrgAdminOrSuperAdmin(Project project) {
        if (SecurityUtils.isSuperAdmin()) {
            return true;
        }
        if (project.getOrganization() == null) {
            return false;
        }
        UUID projectOrgId = project.getOrganization().getId();
        return SecurityUtils.isAdmin()
                && SecurityUtils.getCurrentOrganizationId()
                        .filter(projectOrgId::equals)
                        .isPresent();
    }
}
