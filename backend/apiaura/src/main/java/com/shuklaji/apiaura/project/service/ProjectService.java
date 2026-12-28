package com.shuklaji.apiaura.project.service;

import com.shuklaji.apiaura.project.dto.request.AddProjectMemberRequest;
import com.shuklaji.apiaura.project.dto.request.CreateProjectRequest;
import com.shuklaji.apiaura.project.dto.request.UpdateProjectMemberRoleRequest;
import com.shuklaji.apiaura.project.dto.request.UpdateProjectRequest;
import com.shuklaji.apiaura.project.dto.response.ProjectMemberResponse;
import com.shuklaji.apiaura.project.dto.response.ProjectResponse;

import java.util.List;
import java.util.UUID;

public interface ProjectService {

    List<ProjectResponse> getMyProjects(UUID userId);

    ProjectResponse getById(UUID projectId, UUID userId);

    ProjectResponse create(UUID userId, CreateProjectRequest request);

    ProjectResponse update(UUID projectId, UUID userId, UpdateProjectRequest request);

    void delete(UUID projectId, UUID userId);

    List<ProjectMemberResponse> getMembers(UUID projectId, UUID userId);

    ProjectMemberResponse addMember(UUID projectId, UUID currentUserId, AddProjectMemberRequest request);

    ProjectMemberResponse updateMemberRole(
            UUID projectId,
            UUID currentUserId,
            UUID targetUserId,
            UpdateProjectMemberRoleRequest request
    );

    void removeMember(UUID projectId, UUID currentUserId, UUID targetUserId);
}
