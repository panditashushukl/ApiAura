package com.shuklaji.apiaura.execution.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.execution.entity.ExecutionLog;
import com.shuklaji.apiaura.execution.repository.ExecutionLogRepository;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/execution-logs")
@RequiredArgsConstructor
public class ExecutionLogController {

    private final ExecutionLogRepository executionLogRepository;
    private final ProjectAccessHelper projectAccessHelper;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ExecutionLog>> getLogs(@RequestParam(required = false) UUID projectId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        if (projectId != null) {
            projectAccessHelper.requireMember(projectId, userId);
            return ApiResponse.success(executionLogRepository.findTop50ByProjectIdOrderByCreatedAtDesc(projectId));
        }
        return ApiResponse.success(executionLogRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId));
    }

    @DeleteMapping("/project/{projectId}")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    public ApiResponse<Void> clearProjectLogs(@PathVariable UUID projectId) {
        projectAccessHelper.requireEditor(projectId, SecurityUtils.getCurrentUserId());
        executionLogRepository.deleteAllByProjectId(projectId);
        return ApiResponse.success("Execution history cleared");
    }
}
