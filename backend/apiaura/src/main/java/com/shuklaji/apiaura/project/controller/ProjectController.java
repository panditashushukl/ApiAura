package com.shuklaji.apiaura.project.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.project.dto.request.AddProjectMemberRequest;
import com.shuklaji.apiaura.project.dto.request.CreateProjectRequest;
import com.shuklaji.apiaura.project.dto.request.UpdateProjectMemberRoleRequest;
import com.shuklaji.apiaura.project.dto.request.UpdateProjectRequest;
import com.shuklaji.apiaura.project.dto.response.ProjectMemberResponse;
import com.shuklaji.apiaura.project.dto.response.ProjectResponse;
import com.shuklaji.apiaura.project.service.ProjectService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ProjectResponse>> getMyProjects() {
        return ApiResponse.success(projectService.getMyProjects(SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/{projectId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ProjectResponse> getById(@PathVariable UUID projectId) {
        return ApiResponse.success(projectService.getById(projectId, SecurityUtils.getCurrentUserId()));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<ProjectResponse>> create(
            @Valid @RequestBody CreateProjectRequest request
    ) {
        ProjectResponse created = projectService.create(SecurityUtils.getCurrentUserId(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Project created", created));
    }

    @PatchMapping("/{projectId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ProjectResponse> update(
            @PathVariable UUID projectId,
            @Valid @RequestBody UpdateProjectRequest request
    ) {
        return ApiResponse.success(
                "Project updated",
                projectService.update(projectId, SecurityUtils.getCurrentUserId(), request)
        );
    }

    @DeleteMapping("/{projectId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> delete(@PathVariable UUID projectId) {
        projectService.delete(projectId, SecurityUtils.getCurrentUserId());
        return ApiResponse.success("Project deleted");
    }

    @GetMapping("/{projectId}/members")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ProjectMemberResponse>> getMembers(@PathVariable UUID projectId) {
        return ApiResponse.success(projectService.getMembers(projectId, SecurityUtils.getCurrentUserId()));
    }

    @PostMapping("/{projectId}/members")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<ProjectMemberResponse>> addMember(
            @PathVariable UUID projectId,
            @Valid @RequestBody AddProjectMemberRequest request
    ) {
        ProjectMemberResponse member = projectService.addMember(
                projectId,
                SecurityUtils.getCurrentUserId(),
                request
        );
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Project member added", member));
    }

    @PatchMapping("/{projectId}/members/{userId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ProjectMemberResponse> updateMemberRole(
            @PathVariable UUID projectId,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateProjectMemberRoleRequest request
    ) {
        return ApiResponse.success(
                "Project member role updated",
                projectService.updateMemberRole(
                        projectId,
                        SecurityUtils.getCurrentUserId(),
                        userId,
                        request
                )
        );
    }

    @DeleteMapping("/{projectId}/members/{userId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> removeMember(
            @PathVariable UUID projectId,
            @PathVariable UUID userId
    ) {
        projectService.removeMember(projectId, SecurityUtils.getCurrentUserId(), userId);
        return ApiResponse.success("Project member removed");
    }
}
