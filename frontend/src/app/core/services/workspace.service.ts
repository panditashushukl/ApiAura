import { Injectable, inject, signal } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, map, tap } from 'rxjs';
import { environment } from '../../../environments/environment.development';
import { ApiResponse } from '../models/auth.models';
import {
  ActivityAuditLogDto,
  ApiEndpointDto,
  AuditAction,
  AuditEntityType,
  AuditPageResponse,
  CreateApiEndpointPayload,
  CreateEnvironmentPayload,
  CreateFolderPayload,
  CreateMonitorPayload,
  CreateProjectPayload,
  CreateScriptPayload,
  CreateTestCasePayload,
  CreateWorkflowPayload,
  EnvironmentDto,
  ExecuteHttpPayload,
  ExecuteSavedApiPayload,
  ExecuteWorkflowPayload,
  ExecutionLogDto,
  FolderDto,
  HttpExecutionResponse,
  ProjectDto,
  ProjectMemberDto,
  ProjectMemberRole,
  ScriptDto,
  TestCaseDto,
  TestSuiteRunResponse,
  UpdateApiEndpointPayload,
  UpdateEnvironmentPayload,
  UpdateFolderPayload,
  UpdateProjectPayload,
  UpdateScriptPayload,
  UpdateTestCasePayload,
  UpdateWorkflowPayload,
  WorkflowDto,
  WorkflowExecutionResponse,
  WorkflowMonitorDto,
} from '../models/workspace.models';

@Injectable({
  providedIn: 'root',
})
export class WorkspaceService {
  private readonly http = inject(HttpClient);
  private readonly baseUrl = environment.apiBaseUrl;
  readonly projects = signal<ProjectDto[]>([]);
  readonly activeProjectId = signal<string | null>(null);

  // Projects
  getMyProjects(): Observable<ProjectDto[]> {
    return this.http
      .get<ApiResponse<ProjectDto[]>>(`${this.baseUrl}/projects`, { withCredentials: true })
      .pipe(
        map((res) => res.data),
        tap((list) => {
          this.projects.set(list);
          if (list.length > 0 && (!this.activeProjectId() || !list.some((p) => p.id === this.activeProjectId()))) {
            this.activeProjectId.set(list[0].id);
          }
        }),
      );
  }

  createProject(payload: CreateProjectPayload): Observable<ProjectDto> {
    return this.http
      .post<ApiResponse<ProjectDto>>(`${this.baseUrl}/projects`, payload, { withCredentials: true })
      .pipe(map((res) => res.data));
  }

  updateProject(projectId: string, payload: UpdateProjectPayload): Observable<ProjectDto> {
    return this.http
      .patch<ApiResponse<ProjectDto>>(`${this.baseUrl}/projects/${projectId}`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  getProjectMembers(projectId: string): Observable<ProjectMemberDto[]> {
    return this.http
      .get<ApiResponse<ProjectMemberDto[]>>(`${this.baseUrl}/projects/${projectId}/members`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  addProjectMember(
    projectId: string,
    payload: { email?: string; userId?: string; role: ProjectMemberRole },
  ): Observable<ProjectMemberDto> {
    return this.http
      .post<ApiResponse<ProjectMemberDto>>(`${this.baseUrl}/projects/${projectId}/members`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  updateProjectMemberRole(
    projectId: string,
    userId: string,
    role: ProjectMemberRole,
  ): Observable<ProjectMemberDto> {
    return this.http
      .patch<ApiResponse<ProjectMemberDto>>(
        `${this.baseUrl}/projects/${projectId}/members/${userId}`,
        { role },
        { withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  removeProjectMember(projectId: string, userId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/projects/${projectId}/members/${userId}`, {
        withCredentials: true,
      })
      .pipe(map(() => undefined));
  }

  deleteProject(projectId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/projects/${projectId}`, { withCredentials: true })
      .pipe(map(() => undefined));
  }

  // Environments
  getEnvironments(projectId: string): Observable<EnvironmentDto[]> {
    return this.http
      .get<ApiResponse<EnvironmentDto[]>>(`${this.baseUrl}/environments/project/${projectId}`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  createEnvironment(payload: CreateEnvironmentPayload): Observable<EnvironmentDto> {
    return this.http
      .post<ApiResponse<EnvironmentDto>>(`${this.baseUrl}/environments`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  updateEnvironment(environmentId: string, payload: UpdateEnvironmentPayload): Observable<EnvironmentDto> {
    return this.http
      .patch<ApiResponse<EnvironmentDto>>(`${this.baseUrl}/environments/${environmentId}`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  deleteEnvironment(environmentId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/environments/${environmentId}`, {
        withCredentials: true,
      })
      .pipe(map(() => undefined));
  }

  // Folders
  getFolders(projectId: string): Observable<FolderDto[]> {
    return this.http
      .get<ApiResponse<FolderDto[]>>(`${this.baseUrl}/folders/project/${projectId}`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  createFolder(payload: CreateFolderPayload): Observable<FolderDto> {
    return this.http
      .post<ApiResponse<FolderDto>>(`${this.baseUrl}/folders`, payload, { withCredentials: true })
      .pipe(map((res) => res.data));
  }

  updateFolder(folderId: string, payload: UpdateFolderPayload): Observable<FolderDto> {
    return this.http
      .patch<ApiResponse<FolderDto>>(`${this.baseUrl}/folders/${folderId}`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  deleteFolder(folderId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/folders/${folderId}`, { withCredentials: true })
      .pipe(map(() => undefined));
  }

  // APIs
  getApisByFolder(folderId: string): Observable<ApiEndpointDto[]> {
    return this.http
      .get<ApiResponse<ApiEndpointDto[]>>(`${this.baseUrl}/apis/folder/${folderId}`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  createApi(payload: CreateApiEndpointPayload): Observable<ApiEndpointDto> {
    return this.http
      .post<ApiResponse<ApiEndpointDto>>(`${this.baseUrl}/apis`, payload, { withCredentials: true })
      .pipe(map((res) => res.data));
  }

  updateApi(apiId: string, payload: UpdateApiEndpointPayload): Observable<ApiEndpointDto> {
    return this.http
      .patch<ApiResponse<ApiEndpointDto>>(`${this.baseUrl}/apis/${apiId}`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  deleteApi(apiId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/apis/${apiId}`, { withCredentials: true })
      .pipe(map(() => undefined));
  }

  // Test Cases
  getTestCases(apiId: string): Observable<TestCaseDto[]> {
    return this.http
      .get<ApiResponse<TestCaseDto[]>>(`${this.baseUrl}/test-cases/api/${apiId}`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  createTestCase(payload: CreateTestCasePayload): Observable<TestCaseDto> {
    return this.http
      .post<ApiResponse<TestCaseDto>>(`${this.baseUrl}/test-cases`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  updateTestCase(testCaseId: string, payload: UpdateTestCasePayload): Observable<TestCaseDto> {
    return this.http
      .patch<ApiResponse<TestCaseDto>>(`${this.baseUrl}/test-cases/${testCaseId}`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  deleteTestCase(testCaseId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/test-cases/${testCaseId}`, {
        withCredentials: true,
      })
      .pipe(map(() => undefined));
  }

  // Scripts
  getScripts(scope: { projectId?: string; folderId?: string; apiId?: string }): Observable<ScriptDto[]> {
    let params = new HttpParams();
    if (scope.projectId) params = params.set('projectId', scope.projectId);
    if (scope.folderId) params = params.set('folderId', scope.folderId);
    if (scope.apiId) params = params.set('apiId', scope.apiId);
    return this.http
      .get<ApiResponse<ScriptDto[]>>(`${this.baseUrl}/scripts`, {
        params,
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  createScript(payload: CreateScriptPayload): Observable<ScriptDto> {
    return this.http
      .post<ApiResponse<ScriptDto>>(`${this.baseUrl}/scripts`, payload, { withCredentials: true })
      .pipe(map((res) => res.data));
  }

  updateScript(scriptId: string, payload: UpdateScriptPayload): Observable<ScriptDto> {
    return this.http
      .patch<ApiResponse<ScriptDto>>(`${this.baseUrl}/scripts/${scriptId}`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  deleteScript(scriptId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/scripts/${scriptId}`, { withCredentials: true })
      .pipe(map(() => undefined));
  }

  // HTTP Execution
  sendAdHocRequest(payload: ExecuteHttpPayload): Observable<HttpExecutionResponse> {
    return this.http
      .post<ApiResponse<HttpExecutionResponse>>(`${this.baseUrl}/executions/send`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  executeSavedApi(apiId: string, payload?: ExecuteSavedApiPayload): Observable<HttpExecutionResponse> {
    return this.http
      .post<ApiResponse<HttpExecutionResponse>>(
        `${this.baseUrl}/executions/apis/${apiId}`,
        payload ?? {},
        { withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  // Workflows
  getWorkflowsByProject(projectId: string): Observable<WorkflowDto[]> {
    return this.http
      .get<ApiResponse<WorkflowDto[]>>(`${this.baseUrl}/workflows/project/${projectId}`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  createWorkflow(payload: CreateWorkflowPayload): Observable<WorkflowDto> {
    return this.http
      .post<ApiResponse<WorkflowDto>>(`${this.baseUrl}/workflows`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  updateWorkflow(workflowId: string, payload: UpdateWorkflowPayload): Observable<WorkflowDto> {
    return this.http
      .patch<ApiResponse<WorkflowDto>>(`${this.baseUrl}/workflows/${workflowId}`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  deleteWorkflow(workflowId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/workflows/${workflowId}`, {
        withCredentials: true,
      })
      .pipe(map(() => undefined));
  }

  executeWorkflow(
    workflowId: string,
    payload?: ExecuteWorkflowPayload,
  ): Observable<WorkflowExecutionResponse> {
    return this.http
      .post<ApiResponse<WorkflowExecutionResponse>>(
        `${this.baseUrl}/workflows/${workflowId}/execute`,
        payload ?? {},
        { withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  // Test Runner
  runApiTests(apiId: string, environmentId?: string | null): Observable<TestSuiteRunResponse> {
    let params = new HttpParams();
    if (environmentId) params = params.set('environmentId', environmentId);
    return this.http
      .post<ApiResponse<TestSuiteRunResponse>>(
        `${this.baseUrl}/test-cases/api/${apiId}/run`,
        {},
        { params, withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  // Execution History
  getExecutionLogs(projectId?: string | null): Observable<ExecutionLogDto[]> {
    let params = new HttpParams();
    if (projectId) params = params.set('projectId', projectId);
    return this.http
      .get<ApiResponse<ExecutionLogDto[]>>(`${this.baseUrl}/execution-logs`, {
        params,
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  clearExecutionLogs(projectId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/execution-logs/project/${projectId}`, {
        withCredentials: true,
      })
      .pipe(map(() => undefined));
  }

  // Import / Export
  importCollection(
    projectId: string,
    format: 'POSTMAN' | 'OPENAPI',
    content: string,
  ): Observable<{ foldersCreated: number; apisCreated: number }> {
    return this.http
      .post<ApiResponse<{ foldersCreated: number; apisCreated: number }>>(
        `${this.baseUrl}/import-export/projects/${projectId}/import`,
        { format, content },
        { withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  exportCollection(projectId: string): Observable<Record<string, unknown>> {
    return this.http
      .get<ApiResponse<Record<string, unknown>>>(
        `${this.baseUrl}/import-export/projects/${projectId}/export`,
        { withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  // Scheduled Monitors
  getMonitorsByProject(projectId: string): Observable<WorkflowMonitorDto[]> {
    return this.http
      .get<ApiResponse<WorkflowMonitorDto[]>>(`${this.baseUrl}/monitors/project/${projectId}`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  createMonitor(payload: CreateMonitorPayload): Observable<WorkflowMonitorDto> {
    return this.http
      .post<ApiResponse<WorkflowMonitorDto>>(`${this.baseUrl}/monitors`, payload, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  toggleMonitor(monitorId: string, enabled: boolean): Observable<WorkflowMonitorDto> {
    const params = new HttpParams().set('enabled', String(enabled));
    return this.http
      .patch<ApiResponse<WorkflowMonitorDto>>(
        `${this.baseUrl}/monitors/${monitorId}/toggle`,
        {},
        { params, withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  deleteMonitor(monitorId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/monitors/${monitorId}`, {
        withCredentials: true,
      })
      .pipe(map(() => undefined));
  }

  // Activity & Change Audit Logs (Admin / Super Admin)
  getAuditProjects(): Observable<ProjectDto[]> {
    return this.http
      .get<ApiResponse<ProjectDto[]>>(`${this.baseUrl}/audit-logs/projects`, {
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  getProjectAuditLogs(
    projectId: string,
    filters?: {
      entityType?: AuditEntityType | '';
      actorRole?: string;
      action?: AuditAction | '';
      search?: string;
      page?: number;
      size?: number;
    },
  ): Observable<AuditPageResponse> {
    let params = new HttpParams();
    if (filters?.entityType) params = params.set('entityType', filters.entityType);
    if (filters?.actorRole) params = params.set('actorRole', filters.actorRole);
    if (filters?.action) params = params.set('action', filters.action);
    if (filters?.search?.trim()) params = params.set('search', filters.search.trim());
    params = params.set('page', String(filters?.page ?? 0));
    params = params.set('size', String(filters?.size ?? 25));

    return this.http
      .get<ApiResponse<AuditPageResponse>>(`${this.baseUrl}/audit-logs/project/${projectId}`, {
        params,
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  getEntityAuditLogs(
    entityType: AuditEntityType,
    entityId: string,
    page = 0,
    size = 20,
  ): Observable<AuditPageResponse> {
    const params = new HttpParams().set('page', String(page)).set('size', String(size));
    return this.http
      .get<ApiResponse<AuditPageResponse>>(
        `${this.baseUrl}/audit-logs/entity/${entityType}/${entityId}`,
        { params, withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  exportProjectAuditCsv(projectId: string): Observable<string> {
    return this.http.get(`${this.baseUrl}/audit-logs/project/${projectId}/export`, {
      withCredentials: true,
      responseType: 'text',
    });
  }
}
