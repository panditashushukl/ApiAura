package com.shuklaji.apiaura.workflow.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.workflow.dto.request.CreateWorkflowRequest;
import com.shuklaji.apiaura.workflow.dto.request.ExecuteWorkflowRequest;
import com.shuklaji.apiaura.workflow.dto.request.UpdateWorkflowRequest;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowExecutionResponse;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowResponse;
import com.shuklaji.apiaura.workflow.service.WorkflowService;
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
@RequestMapping("/workflows")
@RequiredArgsConstructor
public class WorkflowController {

    private final WorkflowService workflowService;

    @GetMapping("/project/{projectId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<WorkflowResponse>> getByProject(@PathVariable UUID projectId) {
        return ApiResponse.success(workflowService.getByProject(projectId, SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/{workflowId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<WorkflowResponse> getById(@PathVariable UUID workflowId) {
        return ApiResponse.success(workflowService.getById(workflowId, SecurityUtils.getCurrentUserId()));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<WorkflowResponse>> create(
            @Valid @RequestBody CreateWorkflowRequest request
    ) {
        WorkflowResponse created = workflowService.create(SecurityUtils.getCurrentUserId(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Workflow created", created));
    }

    @PatchMapping("/{workflowId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<WorkflowResponse> update(
            @PathVariable UUID workflowId,
            @Valid @RequestBody UpdateWorkflowRequest request
    ) {
        return ApiResponse.success(
                "Workflow updated",
                workflowService.update(workflowId, SecurityUtils.getCurrentUserId(), request)
        );
    }

    @DeleteMapping("/{workflowId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> delete(@PathVariable UUID workflowId) {
        workflowService.delete(workflowId, SecurityUtils.getCurrentUserId());
        return ApiResponse.success("Workflow deleted");
    }

    @PostMapping("/{workflowId}/execute")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<WorkflowExecutionResponse> execute(
            @PathVariable UUID workflowId,
            @RequestBody(required = false) ExecuteWorkflowRequest request
    ) {
        return ApiResponse.success(
                workflowService.execute(workflowId, SecurityUtils.getCurrentUserId(), request)
        );
    }
}
