package com.shuklaji.apiaura.workflow.service;

import com.shuklaji.apiaura.workflow.dto.request.CreateWorkflowRequest;
import com.shuklaji.apiaura.workflow.dto.request.ExecuteWorkflowRequest;
import com.shuklaji.apiaura.workflow.dto.request.UpdateWorkflowRequest;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowExecutionResponse;
import com.shuklaji.apiaura.workflow.dto.response.WorkflowResponse;

import java.util.List;
import java.util.UUID;

public interface WorkflowService {

    List<WorkflowResponse> getByProject(UUID projectId, UUID userId);

    WorkflowResponse getById(UUID workflowId, UUID userId);

    WorkflowResponse create(UUID userId, CreateWorkflowRequest request);

    WorkflowResponse update(UUID workflowId, UUID userId, UpdateWorkflowRequest request);

    void delete(UUID workflowId, UUID userId);

    WorkflowExecutionResponse execute(UUID workflowId, UUID userId, ExecuteWorkflowRequest request);
}
