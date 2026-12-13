package com.shuklaji.apiaura.workflow.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.workflow.dto.request.CreateMonitorRequest;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowMonitorResponse;
import com.shuklaji.apiaura.workflow.service.WorkflowMonitorService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/monitors")
@RequiredArgsConstructor
public class WorkflowMonitorController {

    private final WorkflowMonitorService monitorService;

    @GetMapping("/project/{projectId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<WorkflowMonitorResponse>> getByProject(@PathVariable UUID projectId) {
        return ApiResponse.success(monitorService.getByProject(projectId, SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/workflow/{workflowId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<WorkflowMonitorResponse>> getByWorkflow(@PathVariable UUID workflowId) {
        return ApiResponse.success(monitorService.getByWorkflow(workflowId, SecurityUtils.getCurrentUserId()));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<WorkflowMonitorResponse>> create(
            @Valid @RequestBody CreateMonitorRequest request
    ) {
        WorkflowMonitorResponse created = monitorService.create(SecurityUtils.getCurrentUserId(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Monitor created", created));
    }

    @PatchMapping("/{monitorId}/toggle")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<WorkflowMonitorResponse> toggle(
            @PathVariable UUID monitorId,
            @RequestParam boolean enabled
    ) {
        return ApiResponse.success(
                "Monitor updated",
                monitorService.toggle(monitorId, SecurityUtils.getCurrentUserId(), enabled)
        );
    }

    @DeleteMapping("/{monitorId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> delete(@PathVariable UUID monitorId) {
        monitorService.delete(monitorId, SecurityUtils.getCurrentUserId());
        return ApiResponse.success("Monitor deleted");
    }
}
