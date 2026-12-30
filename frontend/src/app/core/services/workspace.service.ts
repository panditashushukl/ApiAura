import { Injectable, inject, signal } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, map, tap } from 'rxjs';
import { environment } from '../../../environments/environment.development';
import { ApiCacheService, CACHE_POLICIES } from '../data/api-cache.service';
import { ApiResponse } from '../models/auth.models';
import {
  ActivityAuditLogDto,
  ApiEndpointDto,
  AsyncJobDto,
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
  CursorPageResponse,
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
  private readonly apiCache = inject(ApiCacheService);
  private readonly baseUrl = environment.apiBaseUrl;
  readonly projects = signal<ProjectDto[]>([]);
  readonly activeProjectId = signal<string | null>(null);

  clearState(): void {
    this.projects.set([]);
    this.activeProjectId.set(null);
    this.apiCache.invalidateByPrefix('workspace:');
  }

  // Projects
  getMyProjects(forceRefresh = false): Observable<ProjectDto[]> {
    return this.apiCache
      .fetch(
        'workspace:projects',
        () =>
          this.http
            .get<ApiResponse<ProjectDto[]>>(`${this.baseUrl}/projects`, { withCredentials: true })
            .pipe(map((res) => res.data)),
        CACHE_POLICIES.LIST,
        { forceRefresh },
      )
      .pipe(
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
      .pipe(
        map((res) => res.data),
        tap((created) => {
          this.apiCache.invalidateByPrefix('workspace:projects');
          this.apiCache.invalidateByPrefix('workspace:auditProjects');
          this.projects.update((prev) => [...prev, created]);
        }),
      );
  }

  updateProject(projectId: string, payload: UpdateProjectPayload): Observable<ProjectDto> {
    return this.http
      .patch<ApiResponse<ProjectDto>>(`${this.baseUrl}/projects/${projectId}`, payload, {
        withCredentials: true,
      })
      .pipe(
        map((res) => res.data),
        tap((updated) => {
          this.apiCache.invalidateByPrefix('workspace:projects');
          this.projects.update((prev) => prev.map((p) => (p.id === projectId ? updated : p)));
        }),
      );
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
      .pipe(
        map(() => undefined),
        tap(() => {
          this.apiCache.invalidateByPrefix('workspace:');
          this.projects.update((prev) => prev.filter((p) => p.id !== projectId));
          if (this.activeProjectId() === projectId) {
            this.activeProjectId.set(this.projects()[0]?.id ?? null);
          }
        }),
      );
  }

  // Environments
  getEnvironments(projectId: string, forceRefresh = false): Observable<EnvironmentDto[]> {
    return this.apiCache.fetch(
      `workspace:envs:${projectId}`,
      () =>
        this.http
          .get<ApiResponse<EnvironmentDto[]>>(`${this.baseUrl}/environments/project/${projectId}`, {
            withCredentials: true,
          })
          .pipe(map((res) => res.data)),
      CACHE_POLICIES.LIST,
      { forceRefresh },
    );
  }

  createEnvironment(payload: CreateEnvironmentPayload): Observable<EnvironmentDto> {
    return this.http
      .post<ApiResponse<EnvironmentDto>>(`${this.baseUrl}/environments`, payload, {
        withCredentials: true,
      })
      .pipe(
        map((res) => res.data),
        tap(() => this.apiCache.invalidateByPrefix(`workspace:envs:${payload.projectId}`)),
      );
  }

  updateEnvironment(environmentId: string, payload: UpdateEnvironmentPayload): Observable<EnvironmentDto> {
    return this.http
      .patch<ApiResponse<EnvironmentDto>>(`${this.baseUrl}/environments/${environmentId}`, payload, {
        withCredentials: true,
      })
      .pipe(
        map((res) => res.data),
        tap((env) => this.apiCache.invalidateByPrefix(`workspace:envs:${env.projectId}`)),
      );
  }

  deleteEnvironment(environmentId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/environments/${environmentId}`, {
        withCredentials: true,
      })
      .pipe(
        map(() => undefined),
        tap(() => this.apiCache.invalidateByPrefix('workspace:envs:')),
      );
  }

  // Folders
  getFolders(projectId: string, forceRefresh = false): Observable<FolderDto[]> {
    return this.apiCache.fetch(
      `workspace:folders:${projectId}`,
      () =>
        this.http
          .get<ApiResponse<FolderDto[]>>(`${this.baseUrl}/folders/project/${projectId}`, {
            withCredentials: true,
          })
          .pipe(map((res) => res.data)),
      CACHE_POLICIES.LIST,
      { forceRefresh },
    );
  }

  createFolder(payload: CreateFolderPayload): Observable<FolderDto> {
    return this.http
      .post<ApiResponse<FolderDto>>(`${this.baseUrl}/folders`, payload, { withCredentials: true })
      .pipe(
        map((res) => res.data),
        tap(() => this.apiCache.invalidateByPrefix(`workspace:folders:${payload.projectId}`)),
      );
  }

  updateFolder(folderId: string, payload: UpdateFolderPayload): Observable<FolderDto> {
    return this.http
      .patch<ApiResponse<FolderDto>>(`${this.baseUrl}/folders/${folderId}`, payload, {
        withCredentials: true,
      })
      .pipe(
        map((res) => res.data),
        tap((f) => this.apiCache.invalidateByPrefix(`workspace:folders:${f.projectId}`)),
      );
  }

  deleteFolder(folderId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/folders/${folderId}`, { withCredentials: true })
      .pipe(
        map(() => undefined),
        tap(() => {
          this.apiCache.invalidateByPrefix('workspace:folders:');
          this.apiCache.invalidateByPrefix('workspace:apis:');
          this.apiCache.invalidateByPrefix('workspace:projectApis:');
        }),
      );
  }

  // APIs
  getApisByProject(projectId: string, forceRefresh = false): Observable<ApiEndpointDto[]> {
    return this.apiCache.fetch(
      `workspace:projectApis:${projectId}`,
      () =>
        this.http
          .get<ApiResponse<ApiEndpointDto[]>>(`${this.baseUrl}/apis/project/${projectId}`, {
            withCredentials: true,
          })
          .pipe(map((res) => res.data)),
      CACHE_POLICIES.OPERATIONAL,
      { forceRefresh },
    );
  }

  getApisByFolder(folderId: string, forceRefresh = false): Observable<ApiEndpointDto[]> {
    return this.apiCache.fetch(
      `workspace:apis:${folderId}`,
      () =>
        this.http
          .get<ApiResponse<ApiEndpointDto[]>>(`${this.baseUrl}/apis/folder/${folderId}`, {
            withCredentials: true,
          })
          .pipe(map((res) => res.data)),
      CACHE_POLICIES.OPERATIONAL,
      { forceRefresh },
    );
  }

  createApi(payload: CreateApiEndpointPayload): Observable<ApiEndpointDto> {
    return this.http
      .post<ApiResponse<ApiEndpointDto>>(`${this.baseUrl}/apis`, payload, { withCredentials: true })
      .pipe(
        map((res) => res.data),
        tap((api) => {
          this.apiCache.invalidateByPrefix(`workspace:apis:${payload.folderId}`);
          this.apiCache.invalidateByPrefix(`workspace:projectApis:${api.projectId}`);
        }),
      );
  }

  updateApi(apiId: string, payload: UpdateApiEndpointPayload): Observable<ApiEndpointDto> {
    return this.http
      .patch<ApiResponse<ApiEndpointDto>>(`${this.baseUrl}/apis/${apiId}`, payload, {
        withCredentials: true,
      })
      .pipe(
        map((res) => res.data),
        tap((api) => {
          this.apiCache.invalidateByPrefix(`workspace:apis:${api.folderId}`);
          this.apiCache.invalidateByPrefix(`workspace:projectApis:${api.projectId}`);
        }),
      );
  }

  deleteApi(apiId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/apis/${apiId}`, { withCredentials: true })
      .pipe(
        map(() => undefined),
        tap(() => {
          this.apiCache.invalidateByPrefix('workspace:apis:');
          this.apiCache.invalidateByPrefix('workspace:projectApis:');
        }),
      );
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
      .pipe(
        map((res) => res.data),
        tap(() => {
          this.apiCache.invalidateByPrefix(`workspace:folders:${projectId}`);
          this.apiCache.invalidateByPrefix('workspace:apis:');
          this.apiCache.invalidateByPrefix(`workspace:projectApis:${projectId}`);
        }),
      );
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
  getAuditProjects(forceRefresh = false): Observable<ProjectDto[]> {
    return this.apiCache.fetch(
      'workspace:auditProjects',
      () =>
        this.http
          .get<ApiResponse<ProjectDto[]>>(`${this.baseUrl}/audit-logs/projects`, {
            withCredentials: true,
          })
          .pipe(map((res) => res.data)),
      CACHE_POLICIES.LIST,
      { forceRefresh },
    );
  }

  getProjectAuditLogsCursor(
    projectId: string,
    filters?: {
      entityType?: AuditEntityType | '';
      actorRole?: string;
      action?: AuditAction | '';
      search?: string;
      cursor?: string | null;
      size?: number;
    },
  ): Observable<CursorPageResponse<ActivityAuditLogDto>> {
    let params = new HttpParams();
    if (filters?.entityType) params = params.set('entityType', filters.entityType);
    if (filters?.actorRole) params = params.set('actorRole', filters.actorRole);
    if (filters?.action) params = params.set('action', filters.action);
    if (filters?.search?.trim()) params = params.set('search', filters.search.trim());
    if (filters?.cursor) params = params.set('cursor', filters.cursor);
    params = params.set('size', String(filters?.size ?? 25));

    return this.http
      .get<ApiResponse<CursorPageResponse<ActivityAuditLogDto>>>(
        `${this.baseUrl}/audit-logs/project/${projectId}/cursor`,
        { params, withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  exportProjectAuditAsync(projectId: string, idempotencyKey?: string): Observable<AsyncJobDto> {
    const headers: Record<string, string> = idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {};
    return this.http
      .post<ApiResponse<AsyncJobDto>>(
        `${this.baseUrl}/audit-logs/project/${projectId}/export-async`,
        {},
        { headers, withCredentials: true },
      )
      .pipe(map((res) => res.data));
  }

  getAsyncJob(jobId: string): Observable<AsyncJobDto> {
    return this.http
      .get<ApiResponse<AsyncJobDto>>(`${this.baseUrl}/jobs/${jobId}`, { withCredentials: true })
      .pipe(map((res) => res.data));
  }

  downloadAsyncJob(jobId: string): Observable<string> {
    return this.http.get(`${this.baseUrl}/jobs/${jobId}/download`, {
      withCredentials: true,
      responseType: 'text',
    });
  }

  getExecutionLogsCursor(paramsObj: {
    projectId?: string | null;
    method?: string;
    success?: boolean | null;
    search?: string;
    cursor?: string | null;
    size?: number;
  }): Observable<CursorPageResponse<ExecutionLogDto>> {
    let params = new HttpParams();
    if (paramsObj.projectId) params = params.set('projectId', paramsObj.projectId);
    if (paramsObj.method) params = params.set('method', paramsObj.method);
    if (paramsObj.success !== null && paramsObj.success !== undefined) {
      params = params.set('success', String(paramsObj.success));
    }
    if (paramsObj.search?.trim()) params = params.set('search', paramsObj.search.trim());
    if (paramsObj.cursor) params = params.set('cursor', paramsObj.cursor);
    params = params.set('size', String(paramsObj.size ?? 25));

    return this.http
      .get<ApiResponse<CursorPageResponse<ExecutionLogDto>>>(`${this.baseUrl}/execution-logs/cursor`, {
        params,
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
