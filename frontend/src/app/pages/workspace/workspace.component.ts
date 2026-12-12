import { CommonModule } from '@angular/common';
import { Component, HostListener, OnInit, computed, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { LogoComponent } from '../../components/logo/logo';
import {
  ApiEndpointDto,
  EnvironmentDto,
  FolderDto,
  HttpExecutionResponse,
  HttpMethod,
  KeyValuePair,
  ProjectDto,
  ProjectMemberRole,
  ScriptDto,
  ScriptType,
  TestCaseDto,
} from '../../core/models/workspace.models';
import { AuthModalService } from '../../core/services/auth-modal.service';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';

type RequestTab = 'params' | 'headers' | 'body' | 'scripts' | 'tests';
type ResponseTab = 'body' | 'headers';

@Component({
  selector: 'app-workspace',
  standalone: true,
  imports: [CommonModule, FormsModule, LogoComponent],
  templateUrl: './workspace.component.html',
})
export class WorkspaceComponent implements OnInit {
  readonly authService = inject(AuthService);
  readonly authModalService = inject(AuthModalService);
  private readonly workspaceService = inject(WorkspaceService);

  readonly httpMethods: HttpMethod[] = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD', 'OPTIONS'];

  // Collections & Selection
  readonly projects = signal<ProjectDto[]>([]);
  readonly selectedProjectId = signal<string | null>(null);
  readonly currentProjectRole = signal<ProjectMemberRole | null>(null);
  readonly environments = signal<EnvironmentDto[]>([]);
  readonly selectedEnvironmentId = signal<string | null>(null);
  readonly folders = signal<FolderDto[]>([]);
  readonly expandedFolderIds = signal<Set<string>>(new Set());
  readonly apisByFolder = signal<Record<string, ApiEndpointDto[]>>({});
  readonly selectedApi = signal<ApiEndpointDto | null>(null);

  // Role-based RBAC permissions for the active project
  readonly isProjectOwner = computed(
    () => this.currentProjectRole() === 'OWNER' || this.authService.isSuperAdmin(),
  );
  readonly canEditProject = computed(() => {
    const role = this.currentProjectRole();
    return (
      role === 'OWNER' ||
      role === 'EDITOR' ||
      role === 'MEMBER' ||
      this.authService.isSuperAdmin()
    );
  });
  readonly selectedProject = computed(
    () => this.projects().find((p) => p.id === this.selectedProjectId()) ?? null,
  );

  // Request Builder State
  readonly requestName = signal<string>('Untitled Request');
  readonly method = signal<HttpMethod>('GET');
  readonly url = signal<string>('https://jsonplaceholder.typicode.com/todos/1');
  readonly paramRows = signal<KeyValuePair[]>([{ key: '', value: '', enabled: true }]);
  readonly headerRows = signal<KeyValuePair[]>([
    { key: 'Content-Type', value: 'application/json', enabled: true },
  ]);
  readonly bodyText = signal<string>('');
  readonly activeRequestTab = signal<RequestTab>('params');

  // Scripts & Test Cases for selected API
  readonly scripts = signal<ScriptDto[]>([]);
  readonly testCases = signal<TestCaseDto[]>([]);
  readonly newScriptType = signal<ScriptType>('PRE_REQUEST');
  readonly newScriptContent = signal<string>('');
  readonly newTestCaseName = signal<string>('');
  readonly newTestCaseStatus = signal<number>(200);

  // Response State
  readonly isSending = signal<boolean>(false);
  readonly executionResponse = signal<HttpExecutionResponse | null>(null);
  readonly activeResponseTab = signal<ResponseTab>('body');
  readonly isFullScreen = signal<boolean>(false);

  // UI Feedback & Modals
  readonly statusMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);

  // Project Create / Edit Modal
  readonly showProjectModal = signal<boolean>(false);
  readonly editingProjectId = signal<string | null>(null);
  readonly projectFormName = signal<string>('');
  readonly projectFormBaseUrl = signal<string>('');
  readonly projectFormDesc = signal<string>('');

  // Folder Create / Edit
  readonly showNewFolderInput = signal<boolean>(false);
  readonly newFolderName = signal<string>('');
  readonly editingFolderId = signal<string | null>(null);
  readonly editingFolderName = signal<string>('');

  // API Create Modal
  readonly showNewApiModal = signal<boolean>(false);
  readonly newApiFolderId = signal<string | null>(null);
  readonly newApiName = signal<string>('');

  // Environment Create / Edit Modal
  readonly showEnvModal = signal<boolean>(false);
  readonly editingEnvId = signal<string | null>(null);
  readonly envFormName = signal<string>('');
  readonly envFormVars = signal<KeyValuePair[]>([
    { key: 'baseUrl', value: 'http://localhost:8080', enabled: true },
  ]);
  readonly envFormDefault = signal<boolean>(false);

  readonly formattedResponseBody = computed(() => {
    const res = this.executionResponse();
    if (!res?.body) return '';
    try {
      const parsed = JSON.parse(res.body);
      return JSON.stringify(parsed, null, 2);
    } catch {
      return res.body;
    }
  });

  readonly responseHeaderEntries = computed(() => {
    const headers = this.executionResponse()?.headers;
    if (!headers) return [];
    return Object.entries(headers).map(([key, values]) => ({
      key,
      value: Array.isArray(values) ? values.join(', ') : String(values),
    }));
  });

  constructor() {
    effect(() => {
      if (this.authService.isAuthenticated()) {
        this.loadProjects();
      } else {
        this.projects.set([]);
        this.selectedProjectId.set(null);
        this.currentProjectRole.set(null);
        this.folders.set([]);
        this.environments.set([]);
      }
    });
  }

  ngOnInit(): void {
    if (this.authService.isAuthenticated()) {
      this.loadProjects();
    }
  }

  @HostListener('window:keydown.escape')
  onEscapeKey(): void {
    if (this.isFullScreen()) {
      this.isFullScreen.set(false);
    }
  }

  toggleFullScreen(): void {
    this.isFullScreen.update((v) => !v);
  }

  loadProjects(): void {
    this.workspaceService.getMyProjects().subscribe({
      next: (list) => {
        this.projects.set(list);
        if (list.length > 0 && !this.selectedProjectId()) {
          this.selectProject(list[0].id);
        }
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to load projects'),
    });
  }

  selectProject(projectId: string): void {
    this.selectedProjectId.set(projectId);
    this.selectedApi.set(null);
    this.apisByFolder.set({});
    this.currentProjectRole.set(null);
    this.loadProjectRole(projectId);
    this.loadEnvironments(projectId);
    this.loadFolders(projectId);
  }

  loadProjectRole(projectId: string): void {
    const currentUserId = this.authService.currentUser()?.id;
    if (!currentUserId) return;
    this.workspaceService.getProjectMembers(projectId).subscribe({
      next: (members) => {
        const me = members.find((m) => m.userId === currentUserId);
        this.currentProjectRole.set(me ? me.role : null);
      },
      error: () => this.currentProjectRole.set(null),
    });
  }

  loadEnvironments(projectId: string): void {
    this.workspaceService.getEnvironments(projectId).subscribe({
      next: (envs) => {
        this.environments.set(envs);
        const def = envs.find((e) => e.isDefault);
        this.selectedEnvironmentId.set(def ? def.id : null);
      },
      error: () => this.environments.set([]),
    });
  }

  loadFolders(projectId: string): void {
    this.workspaceService.getFolders(projectId).subscribe({
      next: (list) => {
        this.folders.set(list);
        const expanded = new Set(list.map((f) => f.id));
        this.expandedFolderIds.set(expanded);
        list.forEach((folder) => this.loadApisForFolder(folder.id));
      },
      error: () => this.folders.set([]),
    });
  }

  loadApisForFolder(folderId: string): void {
    this.workspaceService.getApisByFolder(folderId).subscribe({
      next: (apis) => {
        this.apisByFolder.update((prev) => ({ ...prev, [folderId]: apis }));
      },
    });
  }

  toggleFolder(folderId: string): void {
    this.expandedFolderIds.update((set) => {
      const next = new Set(set);
      if (next.has(folderId)) {
        next.delete(folderId);
      } else {
        next.add(folderId);
      }
      return next;
    });
  }

  selectApi(api: ApiEndpointDto): void {
    this.selectedApi.set(api);
    this.requestName.set(api.name);
    this.method.set(api.method);
    this.url.set(api.url);
    this.bodyText.set(api.body ?? '');
    this.headerRows.set(this.mapToRows(api.headers));
    this.paramRows.set(this.mapToRows(api.queryParams));
    this.executionResponse.set(null);
    this.loadApiExtras(api.id);
  }

  loadApiExtras(apiId: string): void {
    this.workspaceService.getScripts({ apiId }).subscribe({
      next: (list) => this.scripts.set(list),
      error: () => this.scripts.set([]),
    });
    this.workspaceService.getTestCases(apiId).subscribe({
      next: (list) => this.testCases.set(list),
      error: () => this.testCases.set([]),
    });
  }

  newAdHocRequest(): void {
    this.selectedApi.set(null);
    this.requestName.set('Untitled Request');
    this.method.set('GET');
    this.url.set('http://localhost:8080/api/v1/health');
    this.paramRows.set([{ key: '', value: '', enabled: true }]);
    this.headerRows.set([{ key: 'Content-Type', value: 'application/json', enabled: true }]);
    this.bodyText.set('');
    this.scripts.set([]);
    this.testCases.set([]);
    this.executionResponse.set(null);
  }

  sendRequest(): void {
    const currentUrl = this.url().trim();
    if (!currentUrl) {
      this.showError('Please enter a request URL');
      return;
    }

    this.isSending.set(true);
    this.errorMessage.set(null);

    const headers = this.rowsToMap(this.headerRows());
    const queryParams = this.rowsToMap(this.paramRows());
    const envId = this.selectedEnvironmentId();
    const saved = this.selectedApi();

    const obs = saved
      ? this.workspaceService.executeSavedApi(saved.id, {
          environmentId: envId,
          headerOverrides: headers,
          queryParamOverrides: queryParams,
          bodyOverride: this.bodyText() || undefined,
        })
      : this.workspaceService.sendAdHocRequest({
          method: this.method(),
          url: currentUrl,
          headers,
          queryParams,
          body: this.bodyText() || undefined,
          environmentId: envId,
        });

    obs.subscribe({
      next: (res) => {
        this.executionResponse.set(res);
        this.isSending.set(false);
      },
      error: (err) => {
        this.isSending.set(false);
        this.showError(err?.error?.message || 'Failed to execute request');
      },
    });
  }

  saveCurrentApi(): void {
    if (!this.canEditProject()) return;
    const saved = this.selectedApi();
    if (!saved) {
      const firstFolder = this.folders()[0];
      if (!firstFolder) {
        this.showError('Create a project and folder first to save this API');
        return;
      }
      this.openNewApiModal(firstFolder.id);
      return;
    }

    this.workspaceService
      .updateApi(saved.id, {
        name: this.requestName().trim() || saved.name,
        method: this.method(),
        url: this.url().trim(),
        headers: this.rowsToMap(this.headerRows()),
        queryParams: this.rowsToMap(this.paramRows()),
        body: this.bodyText(),
      })
      .subscribe({
        next: (updated) => {
          this.selectedApi.set(updated);
          this.loadApisForFolder(updated.folderId);
          this.showStatus('API saved');
        },
        error: (err) => this.showError(err?.error?.message || 'Failed to save API'),
      });
  }

  // Project CRUD
  openCreateProjectModal(): void {
    this.editingProjectId.set(null);
    this.projectFormName.set('');
    this.projectFormBaseUrl.set('');
    this.projectFormDesc.set('');
    this.showProjectModal.set(true);
  }

  openEditProjectModal(): void {
    const proj = this.selectedProject();
    if (!proj || !this.canEditProject()) return;
    this.editingProjectId.set(proj.id);
    this.projectFormName.set(proj.name);
    this.projectFormBaseUrl.set(proj.baseUrl ?? '');
    this.projectFormDesc.set(proj.description ?? '');
    this.showProjectModal.set(true);
  }

  saveProject(): void {
    const name = this.projectFormName().trim();
    if (!name) return;

    const editId = this.editingProjectId();
    if (editId) {
      this.workspaceService
        .updateProject(editId, {
          name,
          baseUrl: this.projectFormBaseUrl().trim() || undefined,
          description: this.projectFormDesc().trim() || undefined,
        })
        .subscribe({
          next: (updated) => {
            this.showProjectModal.set(false);
            this.projects.update((prev) => prev.map((p) => (p.id === updated.id ? updated : p)));
            this.showStatus('Project updated');
          },
          error: (err) => this.showError(err?.error?.message || 'Failed to update project'),
        });
    } else {
      this.workspaceService
        .createProject({
          name,
          baseUrl: this.projectFormBaseUrl().trim() || undefined,
          description: this.projectFormDesc().trim() || undefined,
        })
        .subscribe({
          next: (created) => {
            this.showProjectModal.set(false);
            this.projects.update((prev) => [...prev, created]);
            this.selectProject(created.id);
            this.showStatus('Project created');
          },
          error: (err) => this.showError(err?.error?.message || 'Failed to create project'),
        });
    }
  }

  deleteSelectedProject(): void {
    const proj = this.selectedProject();
    if (!proj || !this.isProjectOwner()) return;

    this.workspaceService.deleteProject(proj.id).subscribe({
      next: () => {
        const remaining = this.projects().filter((p) => p.id !== proj.id);
        this.projects.set(remaining);
        this.selectedProjectId.set(null);
        this.currentProjectRole.set(null);
        this.folders.set([]);
        this.environments.set([]);
        this.newAdHocRequest();
        if (remaining.length > 0) {
          this.selectProject(remaining[0].id);
        }
        this.showStatus('Project deleted');
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to delete project'),
    });
  }

  // Folder CRUD
  createFolder(): void {
    if (!this.canEditProject()) return;
    const projectId = this.selectedProjectId();
    const name = this.newFolderName().trim();
    if (!projectId || !name) return;

    this.workspaceService.createFolder({ projectId, name }).subscribe({
      next: (folder) => {
        this.newFolderName.set('');
        this.showNewFolderInput.set(false);
        this.folders.update((prev) => [...prev, folder]);
        this.expandedFolderIds.update((set) => new Set(set).add(folder.id));
        this.apisByFolder.update((prev) => ({ ...prev, [folder.id]: [] }));
        this.showStatus('Folder created');
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to create folder'),
    });
  }

  startEditFolder(folder: FolderDto, event: Event): void {
    event.stopPropagation();
    if (!this.canEditProject()) return;
    this.editingFolderId.set(folder.id);
    this.editingFolderName.set(folder.name);
  }

  saveFolderEdit(folderId: string): void {
    const name = this.editingFolderName().trim();
    if (!name) return;
    this.workspaceService.updateFolder(folderId, { name }).subscribe({
      next: (updated) => {
        this.editingFolderId.set(null);
        this.folders.update((prev) => prev.map((f) => (f.id === updated.id ? updated : f)));
        this.showStatus('Folder renamed');
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to rename folder'),
    });
  }

  deleteFolder(folderId: string, event: Event): void {
    event.stopPropagation();
    if (!this.canEditProject()) return;
    this.workspaceService.deleteFolder(folderId).subscribe({
      next: () => {
        if (this.selectedApi()?.folderId === folderId) {
          this.newAdHocRequest();
        }
        this.folders.update((prev) => prev.filter((f) => f.id !== folderId));
        this.showStatus('Folder deleted');
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to delete folder'),
    });
  }

  // API CRUD
  openNewApiModal(folderId: string): void {
    if (!this.canEditProject()) return;
    this.newApiFolderId.set(folderId);
    this.newApiName.set(this.selectedApi() ? '' : this.requestName());
    this.showNewApiModal.set(true);
  }

  createApi(): void {
    if (!this.canEditProject()) return;
    const folderId = this.newApiFolderId();
    const name = this.newApiName().trim();
    if (!folderId || !name) return;

    this.workspaceService
      .createApi({
        folderId,
        name,
        method: this.method(),
        url: this.url().trim() || 'http://localhost:8080',
        headers: this.rowsToMap(this.headerRows()),
        queryParams: this.rowsToMap(this.paramRows()),
        body: this.bodyText() || undefined,
      })
      .subscribe({
        next: (created) => {
          this.showNewApiModal.set(false);
          this.newApiName.set('');
          this.loadApisForFolder(folderId);
          this.selectApi(created);
          this.showStatus('API created');
        },
        error: (err) => this.showError(err?.error?.message || 'Failed to create API'),
      });
  }

  deleteApi(api: ApiEndpointDto, event: Event): void {
    event.stopPropagation();
    if (!this.canEditProject()) return;
    this.workspaceService.deleteApi(api.id).subscribe({
      next: () => {
        if (this.selectedApi()?.id === api.id) {
          this.newAdHocRequest();
        }
        this.loadApisForFolder(api.folderId);
        this.showStatus('API deleted');
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to delete API'),
    });
  }

  // Environment CRUD
  openEnvModal(): void {
    this.resetEnvForm();
    this.showEnvModal.set(true);
  }

  editEnvironment(env: EnvironmentDto): void {
    if (!this.canEditProject()) return;
    this.editingEnvId.set(env.id);
    this.envFormName.set(env.name);
    this.envFormDefault.set(env.isDefault);
    this.envFormVars.set(this.mapToRows(env.variables));
  }

  resetEnvForm(): void {
    this.editingEnvId.set(null);
    this.envFormName.set('');
    this.envFormVars.set([{ key: 'baseUrl', value: 'http://localhost:8080', enabled: true }]);
    this.envFormDefault.set(false);
  }

  saveEnvironment(): void {
    if (!this.canEditProject()) return;
    const projectId = this.selectedProjectId();
    const name = this.envFormName().trim();
    if (!projectId || !name) return;

    const editId = this.editingEnvId();
    if (editId) {
      this.workspaceService
        .updateEnvironment(editId, {
          name,
          variables: this.rowsToMap(this.envFormVars()),
          isDefault: this.envFormDefault(),
        })
        .subscribe({
          next: () => {
            this.resetEnvForm();
            this.loadEnvironments(projectId);
            this.showStatus('Environment updated');
          },
          error: (err) => this.showError(err?.error?.message || 'Failed to update environment'),
        });
    } else {
      this.workspaceService
        .createEnvironment({
          projectId,
          name,
          variables: this.rowsToMap(this.envFormVars()),
          isDefault: this.envFormDefault(),
        })
        .subscribe({
          next: () => {
            this.resetEnvForm();
            this.loadEnvironments(projectId);
            this.showStatus('Environment created');
          },
          error: (err) => this.showError(err?.error?.message || 'Failed to create environment'),
        });
    }
  }

  deleteEnvironment(envId: string): void {
    if (!this.canEditProject()) return;
    const projectId = this.selectedProjectId();
    this.workspaceService.deleteEnvironment(envId).subscribe({
      next: () => {
        if (this.editingEnvId() === envId) this.resetEnvForm();
        if (projectId) this.loadEnvironments(projectId);
        this.showStatus('Environment deleted');
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to delete environment'),
    });
  }

  // Scripts CRUD
  addScript(): void {
    if (!this.canEditProject()) return;
    const api = this.selectedApi();
    const content = this.newScriptContent().trim();
    if (!api || !content) return;

    this.workspaceService
      .createScript({
        apiId: api.id,
        type: this.newScriptType(),
        content,
      })
      .subscribe({
        next: (script) => {
          this.newScriptContent.set('');
          this.scripts.update((prev) => [...prev, script]);
          this.showStatus('Script added');
        },
        error: (err) => this.showError(err?.error?.message || 'Failed to add script'),
      });
  }

  toggleScriptEnabled(script: ScriptDto): void {
    if (!this.canEditProject()) return;
    this.workspaceService.updateScript(script.id, { enabled: !script.enabled }).subscribe({
      next: (updated) => {
        this.scripts.update((prev) => prev.map((s) => (s.id === updated.id ? updated : s)));
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to update script'),
    });
  }

  deleteScript(scriptId: string): void {
    if (!this.canEditProject()) return;
    this.workspaceService.deleteScript(scriptId).subscribe({
      next: () => this.scripts.update((prev) => prev.filter((s) => s.id !== scriptId)),
      error: (err) => this.showError(err?.error?.message || 'Failed to delete script'),
    });
  }

  // Test Cases CRUD
  addTestCase(): void {
    if (!this.canEditProject()) return;
    const api = this.selectedApi();
    const name = this.newTestCaseName().trim();
    if (!api || !name) return;

    this.workspaceService
      .createTestCase({
        apiId: api.id,
        name,
        expectedStatus: this.newTestCaseStatus(),
      })
      .subscribe({
        next: (tc) => {
          this.newTestCaseName.set('');
          this.testCases.update((prev) => [...prev, tc]);
          this.showStatus('Test case added');
        },
        error: (err) => this.showError(err?.error?.message || 'Failed to add test case'),
      });
  }

  toggleTestCaseEnabled(tc: TestCaseDto): void {
    if (!this.canEditProject()) return;
    this.workspaceService.updateTestCase(tc.id, { enabled: !tc.enabled }).subscribe({
      next: (updated) => {
        this.testCases.update((prev) => prev.map((t) => (t.id === updated.id ? updated : t)));
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to update test case'),
    });
  }

  deleteTestCase(testCaseId: string): void {
    if (!this.canEditProject()) return;
    this.workspaceService.deleteTestCase(testCaseId).subscribe({
      next: () => this.testCases.update((prev) => prev.filter((t) => t.id !== testCaseId)),
      error: (err) => this.showError(err?.error?.message || 'Failed to delete test case'),
    });
  }

  addRow(target: 'params' | 'headers' | 'env'): void {
    const row: KeyValuePair = { key: '', value: '', enabled: true };
    if (target === 'params') this.paramRows.update((r) => [...r, row]);
    else if (target === 'headers') this.headerRows.update((r) => [...r, row]);
    else this.envFormVars.update((r) => [...r, row]);
  }

  removeRow(target: 'params' | 'headers' | 'env', index: number): void {
    if (target === 'params') this.paramRows.update((r) => r.filter((_, i) => i !== index));
    else if (target === 'headers') this.headerRows.update((r) => r.filter((_, i) => i !== index));
    else this.envFormVars.update((r) => r.filter((_, i) => i !== index));
  }

  formatBodyJson(): void {
    try {
      const parsed = JSON.parse(this.bodyText());
      this.bodyText.set(JSON.stringify(parsed, null, 2));
    } catch {
      this.showError('Body is not valid JSON');
    }
  }

  methodBadgeClass(m: HttpMethod): string {
    switch (m) {
      case 'GET':
        return 'text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border-emerald-500/20';
      case 'POST':
        return 'text-bhagwa-700 dark:text-bhagwa-400 bg-bhagwa-500/10 border-bhagwa-500/25';
      case 'PUT':
      case 'PATCH':
        return 'text-amber-600 dark:text-amber-400 bg-amber-500/10 border-amber-500/25';
      case 'DELETE':
        return 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20';
      default:
        return 'text-secondary bg-subtle border-app';
    }
  }

  statusBadgeClass(code?: number | null): string {
    if (!code) return 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20';
    if (code >= 200 && code < 300) {
      return 'text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border-emerald-500/20';
    }
    if (code >= 300 && code < 400) {
      return 'text-amber-600 dark:text-amber-400 bg-amber-500/10 border-amber-500/25';
    }
    return 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20';
  }

  private mapToRows(map?: Record<string, unknown> | null): KeyValuePair[] {
    if (!map || Object.keys(map).length === 0) {
      return [{ key: '', value: '', enabled: true }];
    }
    return Object.entries(map).map(([key, val]) => ({
      key,
      value: val != null ? String(val) : '',
      enabled: true,
    }));
  }

  private rowsToMap(rows: KeyValuePair[]): Record<string, string> {
    const out: Record<string, string> = {};
    for (const row of rows) {
      if (row.enabled && row.key.trim()) {
        out[row.key.trim()] = row.value;
      }
    }
    return out;
  }

  private showStatus(msg: string): void {
    this.statusMessage.set(msg);
    setTimeout(() => this.statusMessage.set(null), 3000);
  }

  private showError(msg: string): void {
    this.errorMessage.set(msg);
    setTimeout(() => this.errorMessage.set(null), 5000);
  }
}
