import { CommonModule } from '@angular/common';
import { Component, HostListener, OnInit, computed, effect, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { AiCopilotPanelComponent } from '../../components/ai-copilot/ai-copilot-panel.component';
import { LogoComponent } from '../../components/logo/logo';
import { CollectionImportModalComponent } from './components/collection-import-modal.component';
import { EnvQuickDrawerComponent } from './components/env-quick-drawer.component';
import { EnvUrlInputComponent } from './components/env-url-input.component';
import {
  ActivityAuditLogDto,
  ApiEndpointDto,
  EnvironmentDto,
  ExecutionLogDto,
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
import { AiChatService } from '../../core/services/ai-chat.service';
import { AuthModalService } from '../../core/services/auth-modal.service';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';

type RequestTab = 'params' | 'auth' | 'headers' | 'body' | 'scripts' | 'tests' | 'response';
type ResponseTab = 'body' | 'headers' | 'scripts';
type AuthType = 'NONE' | 'BEARER' | 'BASIC' | 'API_KEY';

export interface RequestTabState {
  tabId: string;
  apiId: string | null;
  folderId: string | null;
  name: string;
  method: HttpMethod;
  url: string;
  paramRows: KeyValuePair[];
  headerRows: KeyValuePair[];
  bodyText: string;
  authType: AuthType;
  authToken: string;
  authUsername: string;
  authPassword: string;
  authApiKeyName: string;
  authApiKeyValue: string;
  authApiKeyIn: 'HEADER' | 'QUERY';
  dirty: boolean;
  response: HttpExecutionResponse | null;
}

@Component({
  selector: 'app-workspace',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    LogoComponent,
    AiCopilotPanelComponent,
    EnvUrlInputComponent,
    EnvQuickDrawerComponent,
    CollectionImportModalComponent,
  ],
  templateUrl: './workspace.component.html',
})
export class WorkspaceComponent implements OnInit {
  readonly authService = inject(AuthService);
  readonly authModalService = inject(AuthModalService);
  private readonly workspaceService = inject(WorkspaceService);
  private readonly aiChatService = inject(AiChatService);

  readonly httpMethods: HttpMethod[] = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD', 'OPTIONS'];

  // Collections & Selection
  readonly projects = this.workspaceService.projects;
  readonly selectedProjectId = this.workspaceService.activeProjectId;
  readonly currentProjectRole = signal<ProjectMemberRole | null>(null);
  readonly environments = signal<EnvironmentDto[]>([]);
  readonly selectedEnvironmentId = signal<string | null>(null);
  readonly folders = signal<FolderDto[]>([]);
  readonly expandedFolderIds = signal<Set<string>>(new Set());
  readonly apisByFolder = signal<Record<string, ApiEndpointDto[]>>({});
  readonly selectedApi = signal<ApiEndpointDto | null>(null);

  // Left Panel Mode & History
  readonly collectionsCollapsed = signal<boolean>(false);
  readonly leftPanelMode = signal<'collections' | 'history'>('collections');
  readonly executionLogs = signal<ExecutionLogDto[]>([]);

  // Multi-Tab Request State
  readonly openTabs = signal<RequestTabState[]>([this.createBlankTab()]);
  readonly activeTabId = signal<string>(this.openTabs()[0].tabId);

  // Role-based RBAC permissions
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
  readonly activeEnvironment = computed(
    () => this.environments().find((e) => e.id === this.selectedEnvironmentId()) ?? null,
  );

  // Active Request Builder Signals (synced with active tab)
  readonly requestName = signal<string>('Untitled Request');
  readonly method = signal<HttpMethod>('GET');
  readonly url = signal<string>('https://jsonplaceholder.typicode.com/todos/1');
  readonly paramRows = signal<KeyValuePair[]>([{ key: '', value: '', enabled: true }]);
  readonly headerRows = signal<KeyValuePair[]>([
    { key: 'Content-Type', value: 'application/json', enabled: true },
  ]);
  readonly bodyText = signal<string>('');
  readonly authType = signal<AuthType>('NONE');
  readonly authToken = signal<string>('');
  readonly authUsername = signal<string>('');
  readonly authPassword = signal<string>('');
  readonly authApiKeyName = signal<string>('X-API-Key');
  readonly authApiKeyValue = signal<string>('');
  readonly authApiKeyIn = signal<'HEADER' | 'QUERY'>('HEADER');
  readonly activeRequestTab = signal<RequestTab>('params');

  // Scripts & Test Cases for selected API
  readonly scripts = signal<ScriptDto[]>([]);
  readonly testCases = signal<TestCaseDto[]>([]);
  readonly newScriptType = signal<ScriptType>('PRE_REQUEST');
  readonly newScriptContent = signal<string>('');
  readonly newTestCaseName = signal<string>('');
  readonly newTestCaseStatus = signal<number>(200);

  // Response & Split Pane State
  readonly isSending = signal<boolean>(false);
  readonly executionResponse = signal<HttpExecutionResponse | null>(null);
  readonly activeResponseTab = signal<ResponseTab>('body');
  readonly responseFormatMode = signal<'pretty' | 'raw'>('pretty');
  readonly responseSearchQuery = signal<string>('');
  readonly requestPaneHeight = signal<number>(230);
  private isResizing = false;
  private resizeStartY = 0;
  private resizeStartHeight = 230;

  readonly isFullScreen = signal<boolean>(false);
  readonly showAiCopilot = signal<boolean>(false);

  // Dynamic badge/state signals for icon-driven request tabs and toolbar
  readonly activeParamCount = computed(
    () => this.paramRows().filter((r) => r.enabled && r.key.trim().length > 0).length,
  );
  readonly activeHeaderCount = computed(
    () => this.headerRows().filter((r) => r.enabled && r.key.trim().length > 0).length,
  );
  readonly hasBodyContent = computed(() => this.bodyText().trim().length > 0);
  readonly hasAuthConfigured = computed(() => this.authType() !== 'NONE');
  readonly activeTabDirty = computed(
    () => this.openTabs().find((t) => t.tabId === this.activeTabId())?.dirty ?? false,
  );

  readonly aiExecutionSummary = computed<string | null>(() => {
    const res = this.executionResponse();
    if (!res) return null;
    const bodyPreview = res.body ? res.body.slice(0, 1500) : '';
    return [
      `Method: ${res.method}`,
      `Resolved URL: ${res.resolvedUrl}`,
      `Success: ${res.success}`,
      res.statusCode != null ? `Status: ${res.statusCode} ${res.statusText ?? ''}` : null,
      `Duration: ${res.durationMs} ms`,
      res.error ? `Error: ${res.error}` : null,
      bodyPreview ? `Response Body Preview:\n${bodyPreview}` : null,
    ]
      .filter(Boolean)
      .join('\n');
  });

  // Code Snippet Modal
  readonly showCodeModal = signal<boolean>(false);
  readonly codeSnippetLang = signal<'curl' | 'fetch' | 'java'>('curl');
  readonly codeSnippetResolved = signal<boolean>(true);

  // Entity Change History Drawer
  readonly showEntityHistoryDrawer = signal<boolean>(false);
  readonly entityHistoryLogs = signal<ActivityAuditLogDto[]>([]);

  // UI Feedback & Modals
  readonly statusMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);

  readonly showProjectModal = signal<boolean>(false);
  readonly editingProjectId = signal<string | null>(null);
  readonly projectFormName = signal<string>('');
  readonly projectFormBaseUrl = signal<string>('');
  readonly projectFormDesc = signal<string>('');

  readonly showNewFolderInput = signal<boolean>(false);
  readonly newFolderName = signal<string>('');
  readonly editingFolderId = signal<string | null>(null);
  readonly editingFolderName = signal<string>('');

  readonly showNewApiModal = signal<boolean>(false);
  readonly newApiFolderId = signal<string | null>(null);
  readonly newApiName = signal<string>('');

  readonly showEnvModal = signal<boolean>(false);
  readonly editingEnvId = signal<string | null>(null);
  readonly envFormName = signal<string>('');
  readonly envFormVars = signal<KeyValuePair[]>([
    { key: 'baseUrl', value: 'http://localhost:8080', enabled: true },
  ]);
  readonly envFormDefault = signal<boolean>(false);

  // Postman-style Quick Env Drawer, Inline Missing Variable Add, Field Suggestions & Collection Import
  readonly showEnvQuickDrawer = signal<boolean>(false);
  readonly envQuickDrawerMissingVar = signal<string | null>(null);
  readonly showImportModal = signal<boolean>(false);
  readonly quickAddVarName = signal<string | null>(null);
  readonly quickAddVarValue = signal<string>('');
  readonly quickAddEnvName = signal<string>('Default');
  readonly fieldVarSuggest = signal<{
    field: 'body' | 'param' | 'header' | 'authToken' | 'authApiKey';
    index?: number;
    part?: 'key' | 'value';
    query: string;
    cursor: number;
  } | null>(null);

  readonly activeEnvVariables = computed<Record<string, unknown>>(() => {
    const env = this.activeEnvironment();
    const vars = env?.variables || {};
    const disabled = new Set(env?.disabledVariables || []);
    const active: Record<string, unknown> = {};
    for (const [key, val] of Object.entries(vars)) {
      if (!disabled.has(key)) {
        active[key] = val;
      }
    }
    return active;
  });

  readonly activeEnvDisabledSet = computed(
    () => new Set(this.activeEnvironment()?.disabledVariables || []),
  );

  readonly activeEnvEntries = computed(() =>
    Object.entries(this.activeEnvVariables()).map(([key, val]) => ({
      key,
      value: val != null ? String(val) : '',
    })),
  );

  readonly activeEnvVarCount = computed(() => this.activeEnvEntries().length);
  readonly totalEnvVarCount = computed(() => Object.keys(this.activeEnvironment()?.variables || {}).length);

  readonly filteredFieldSuggestions = computed(() => {
    const state = this.fieldVarSuggest();
    if (!state) return [];
    const q = state.query.trim().toLowerCase();
    const all = this.activeEnvEntries();
    return q ? all.filter((e) => e.key.toLowerCase().includes(q)) : all;
  });

  readonly resolvedUrlPreview = computed(() => {
    const raw = this.url();
    if (!raw.includes('{{')) return null;
    const vars = this.activeEnvVariables();
    return raw.replace(/\{\{\s*([a-zA-Z0-9_.-]+)\s*}}/g, (whole, name: string) =>
      Object.prototype.hasOwnProperty.call(vars, name) && vars[name] != null
        ? String(vars[name])
        : whole,
    );
  });

  readonly detectedUrlVariables = computed(() => {
    const activeVars = this.activeEnvVariables();
    const allVars = this.activeEnvironment()?.variables || {};
    const disabled = this.activeEnvDisabledSet();
    const found = new Map<string, Set<string>>();

    const scan = (text: string | null | undefined, source: string) => {
      if (!text) return;
      for (const m of text.matchAll(/\{\{\s*([a-zA-Z0-9_.-]+)\s*}}/g)) {
        const name = m[1];
        if (!found.has(name)) found.set(name, new Set());
        found.get(name)!.add(source);
      }
    };

    scan(this.url(), 'URL');
    for (const row of this.paramRows()) {
      if (row.enabled) {
        scan(row.key, 'Param');
        scan(row.value, 'Param');
      }
    }
    for (const row of this.headerRows()) {
      if (row.enabled) {
        scan(row.key, 'Header');
        scan(row.value, 'Header');
      }
    }
    scan(this.bodyText(), 'Body');
    if (this.authType() === 'BEARER') scan(this.authToken(), 'Auth');
    if (this.authType() === 'API_KEY') scan(this.authApiKeyValue(), 'Auth');

    return Array.from(found.entries()).map(([name, sources]) => {
      const hasActive = Object.prototype.hasOwnProperty.call(activeVars, name) && activeVars[name] != null;
      const isInactive =
        !hasActive &&
        disabled.has(name) &&
        Object.prototype.hasOwnProperty.call(allVars, name);
      return {
        name,
        resolved: hasActive ? String(activeVars[name]) : null,
        inactive: isInactive,
        sources: Array.from(sources),
      };
    });
  });

  readonly unresolvedVariableNames = computed(() =>
    this.detectedUrlVariables()
      .filter((v) => v.resolved === null)
      .map((v) => v.name),
  );

  readonly formattedResponseBody = computed(() => {
    const res = this.executionResponse();
    if (!res?.body) return '';
    let text = res.body;
    if (this.responseFormatMode() === 'pretty') {
      try {
        text = JSON.stringify(JSON.parse(res.body), null, 2);
      } catch {
        text = res.body;
      }
    }
    const q = this.responseSearchQuery().trim().toLowerCase();
    if (!q) return text;
    return text
      .split('\n')
      .filter((line) => line.toLowerCase().includes(q))
      .join('\n');
  });

  readonly responseHeaderEntries = computed(() => {
    const headers = this.executionResponse()?.headers;
    if (!headers) return [];
    return Object.entries(headers).map(([key, values]) => ({
      key,
      value: Array.isArray(values) ? values.join(', ') : String(values),
    }));
  });

  readonly generatedCodeSnippet = computed(() => {
    const resolveEnabled = this.codeSnippetResolved();
    const activeVars = this.activeEnvVariables();
    const interpolate = (input: string): string => {
      if (!resolveEnabled || !input) return input;
      return input.replace(/\{\{\s*([a-zA-Z0-9_.-]+)\s*}}/g, (whole, name: string) =>
        Object.prototype.hasOwnProperty.call(activeVars, name) && activeVars[name] != null
          ? String(activeVars[name])
          : whole,
      );
    };

    const m = this.method();
    const baseRaw = (this.url().trim() || 'http://localhost:8080');
    const resolvedBase = interpolate(baseRaw);

    const headers: Record<string, string> = {};
    for (const [k, v] of Object.entries(this.rowsToMap(this.headerRows()))) {
      headers[interpolate(k)] = interpolate(v);
    }

    const params: Record<string, string> = {};
    for (const [k, v] of Object.entries(this.rowsToMap(this.paramRows()))) {
      params[interpolate(k)] = interpolate(v);
    }

    // Include Auth configuration in generated snippet
    const auth = this.authType();
    if (auth === 'BEARER' && this.authToken().trim()) {
      headers['Authorization'] ??= `Bearer ${interpolate(this.authToken().trim())}`;
    } else if (auth === 'BASIC') {
      const rawUser = interpolate(this.authUsername());
      const rawPass = interpolate(this.authPassword());
      headers['Authorization'] ??= `Basic ${btoa(`${rawUser}:${rawPass}`)}`;
    } else if (auth === 'API_KEY' && this.authApiKeyName().trim()) {
      const key = interpolate(this.authApiKeyName().trim());
      const val = interpolate(this.authApiKeyValue());
      if (this.authApiKeyIn() === 'QUERY') {
        params[key] ??= val;
      } else {
        headers[key] ??= val;
      }
    }

    let u = resolvedBase;
    const paramEntries = Object.entries(params);
    if (paramEntries.length > 0) {
      const sep = u.includes('?') ? '&' : '?';
      const qs = paramEntries
        .map(([k, v]) => `${encodeURIComponent(k)}=${encodeURIComponent(v)}`)
        .join('&');
      u = `${u}${sep}${qs}`;
    }

    const body = interpolate(this.bodyText().trim());
    const lang = this.codeSnippetLang();

    if (lang === 'curl') {
      const hdrFlags = Object.entries(headers)
        .map(([k, v]) => `  -H '${k.replace(/'/g, "'\\''")}: ${v.replace(/'/g, "'\\''")}'`)
        .join(' \\\n');
      const bodyFlag =
        body && m !== 'GET' && m !== 'HEAD' ? ` \\\n  -d '${body.replace(/'/g, "'\\''")}'` : '';
      return `curl -X ${m} '${u.replace(/'/g, "'\\''")}'${hdrFlags ? ' \\\n' + hdrFlags : ''}${bodyFlag}`;
    }

    if (lang === 'fetch') {
      const opts: Record<string, unknown> = { method: m, headers };
      if (body && m !== 'GET' && m !== 'HEAD') opts['body'] = body;
      return `fetch('${u.replace(/'/g, "\\'")}', ${JSON.stringify(opts, null, 2)})\n  .then(res => res.json())\n  .then(console.log);`;
    }

    const escJava = (s: string) => s.replace(/\\/g, '\\\\').replace(/"/g, '\\"');
    const hdrLines = Object.entries(headers)
      .map(([k, v]) => `    .header("${escJava(k)}", "${escJava(v)}")`)
      .join('\n');
    const javaBody =
      body && m !== 'GET' && m !== 'HEAD'
        ? `HttpRequest.BodyPublishers.ofString("${escJava(body)}")`
        : 'HttpRequest.BodyPublishers.noBody()';
    return `HttpRequest request = HttpRequest.newBuilder()\n    .uri(URI.create("${escJava(u)}"))\n${hdrLines ? hdrLines + '\n' : ''}    .method("${m}", ${javaBody})\n    .build();`;
  });

  constructor() {
    effect(() => {
      if (this.authService.isAuthenticated()) {
        if (this.workspaceService.projects().length === 0) {
          this.loadProjects();
        }
      } else {
        this.currentProjectRole.set(null);
        this.folders.set([]);
        this.environments.set([]);
        this.executionLogs.set([]);
      }
    });

    effect(() => {
      const pid = this.workspaceService.activeProjectId();
      if (this.authService.isAuthenticated() && pid) {
        this.onProjectChanged(pid);
      }
    });

    let lastMutationCount = 0;
    effect(() => {
      const count = this.aiChatService.mutatedProjectCounter();
      if (count > lastMutationCount) {
        lastMutationCount = count;
        const pid = this.selectedProjectId();
        if (pid) {
          this.loadFolders(pid);
          this.loadEnvironments(pid);
          const api = this.selectedApi();
          if (api) {
            this.loadApiExtras(api.id);
          }
        }
      }
    });
  }

  ngOnInit(): void {
    if (this.authService.isAuthenticated() && this.workspaceService.projects().length === 0) {
      this.loadProjects();
    }
  }

  @HostListener('window:keydown.escape')
  onEscapeKey(): void {
    if (this.showEnvQuickDrawer()) {
      this.showEnvQuickDrawer.set(false);
    } else if (this.showImportModal()) {
      this.showImportModal.set(false);
    } else if (this.quickAddVarName()) {
      this.cancelInlineQuickAdd();
    } else if (this.fieldVarSuggest()) {
      this.fieldVarSuggest.set(null);
    } else if (this.showCodeModal()) {
      this.showCodeModal.set(false);
    } else if (this.isFullScreen()) {
      this.isFullScreen.set(false);
    }
  }

  @HostListener('window:mousemove', ['$event'])
  onMouseMove(event: MouseEvent): void {
    if (!this.isResizing) return;
    const delta = event.clientY - this.resizeStartY;
    const next = Math.max(120, Math.min(520, this.resizeStartHeight + delta));
    this.requestPaneHeight.set(next);
  }

  @HostListener('window:mouseup')
  onMouseUp(): void {
    this.isResizing = false;
  }

  startResize(event: MouseEvent): void {
    event.preventDefault();
    this.isResizing = true;
    this.resizeStartY = event.clientY;
    this.resizeStartHeight = this.requestPaneHeight();
  }

  toggleFullScreen(): void {
    this.isFullScreen.update((v) => !v);
  }

  openApiAuditHistory(): void {
    const api = this.selectedApi();
    if (!api) return;
    this.showEntityHistoryDrawer.set(true);
    this.workspaceService.getEntityAuditLogs('API', api.id, 0, 25).subscribe({
      next: (page) => this.entityHistoryLogs.set(page.content),
      error: () => this.entityHistoryLogs.set([]),
    });
  }

  // Multi-Tab Management
  private createBlankTab(): RequestTabState {
    return {
      tabId: 'tab-' + Math.random().toString(36).slice(2, 9),
      apiId: null,
      folderId: null,
      name: 'Untitled Request',
      method: 'GET',
      url: 'https://jsonplaceholder.typicode.com/todos/1',
      paramRows: [{ key: '', value: '', enabled: true }],
      headerRows: [{ key: 'Content-Type', value: 'application/json', enabled: true }],
      bodyText: '',
      authType: 'NONE',
      authToken: '',
      authUsername: '',
      authPassword: '',
      authApiKeyName: 'X-API-Key',
      authApiKeyValue: '',
      authApiKeyIn: 'HEADER',
      dirty: false,
      response: null,
    };
  }

  private persistCurrentTabState(): void {
    const id = this.activeTabId();
    this.openTabs.update((tabs) =>
      tabs.map((t) =>
        t.tabId === id
          ? {
              ...t,
              name: this.requestName(),
              method: this.method(),
              url: this.url(),
              paramRows: this.paramRows(),
              headerRows: this.headerRows(),
              bodyText: this.bodyText(),
              authType: this.authType(),
              authToken: this.authToken(),
              authUsername: this.authUsername(),
              authPassword: this.authPassword(),
              authApiKeyName: this.authApiKeyName(),
              authApiKeyValue: this.authApiKeyValue(),
              authApiKeyIn: this.authApiKeyIn(),
              response: this.executionResponse(),
            }
          : t,
      ),
    );
  }

  private loadTabState(tab: RequestTabState): void {
    this.activeTabId.set(tab.tabId);
    this.requestName.set(tab.name);
    this.method.set(tab.method);
    this.url.set(tab.url);
    this.paramRows.set(tab.paramRows);
    this.headerRows.set(tab.headerRows);
    this.bodyText.set(tab.bodyText);
    this.authType.set(tab.authType);
    this.authToken.set(tab.authToken);
    this.authUsername.set(tab.authUsername);
    this.authPassword.set(tab.authPassword);
    this.authApiKeyName.set(tab.authApiKeyName);
    this.authApiKeyValue.set(tab.authApiKeyValue);
    this.authApiKeyIn.set(tab.authApiKeyIn);
    this.executionResponse.set(tab.response);

    if (tab.apiId) {
      const allApis = Object.values(this.apisByFolder()).flat();
      const found = allApis.find((a) => a.id === tab.apiId) ?? null;
      this.selectedApi.set(found);
      this.loadApiExtras(tab.apiId);
    } else {
      this.selectedApi.set(null);
      this.scripts.set([]);
      this.testCases.set([]);
    }
  }

  switchTab(tabId: string): void {
    if (tabId === this.activeTabId()) return;
    this.persistCurrentTabState();
    const target = this.openTabs().find((t) => t.tabId === tabId);
    if (target) this.loadTabState(target);
  }

  addNewTab(): void {
    this.persistCurrentTabState();
    const tab = this.createBlankTab();
    this.openTabs.update((tabs) => [...tabs, tab]);
    this.loadTabState(tab);
    this.activeRequestTab.set('response');
  }

  closeTab(tabId: string, event: Event): void {
    event.stopPropagation();
    const tabs = this.openTabs();
    if (tabs.length === 1) {
      const fresh = this.createBlankTab();
      this.openTabs.set([fresh]);
      this.loadTabState(fresh);
      return;
    }
    const idx = tabs.findIndex((t) => t.tabId === tabId);
    const remaining = tabs.filter((t) => t.tabId !== tabId);
    this.openTabs.set(remaining);
    if (tabId === this.activeTabId()) {
      const next = remaining[Math.max(0, idx - 1)];
      this.loadTabState(next);
    }
  }

  markDirty(): void {
    const id = this.activeTabId();
    this.openTabs.update((tabs) => tabs.map((t) => (t.tabId === id ? { ...t, dirty: true } : t)));
  }

  loadProjects(): void {
    this.workspaceService.getMyProjects().subscribe({
      error: (err) => this.showError(err?.error?.message || 'Failed to load projects'),
    });
  }

  selectProject(projectId: string): void {
    this.workspaceService.activeProjectId.set(projectId);
  }

  private onProjectChanged(projectId: string): void {
    this.selectedApi.set(null);
    this.apisByFolder.set({});
    this.currentProjectRole.set(null);
    this.loadProjectRole(projectId);
    this.loadEnvironments(projectId);
    this.loadFolders(projectId);
    this.loadHistory(projectId);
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
    forkJoin({
      folders: this.workspaceService.getFolders(projectId),
      apis: this.workspaceService.getApisByProject(projectId),
    }).subscribe({
      next: ({ folders, apis }) => {
        if (this.selectedProjectId() !== projectId) return;
        const grouped: Record<string, ApiEndpointDto[]> = {};
        for (const api of apis) {
          (grouped[api.folderId] ??= []).push(api);
        }
        this.folders.set(folders);
        this.expandedFolderIds.set(new Set(folders.map((f) => f.id)));
        this.apisByFolder.set(grouped);
      },
      error: () => {
        if (this.selectedProjectId() !== projectId) return;
        this.folders.set([]);
        this.apisByFolder.set({});
      },
    });
  }

  loadApisForFolder(folderId: string): void {
    this.workspaceService.getApisByFolder(folderId).subscribe({
      next: (apis) => {
        this.apisByFolder.update((prev) => ({ ...prev, [folderId]: apis }));
      },
    });
  }

  loadHistory(projectId?: string | null): void {
    this.workspaceService.getExecutionLogs(projectId).subscribe({
      next: (logs) => this.executionLogs.set(logs),
      error: () => this.executionLogs.set([]),
    });
  }

  clearHistory(): void {
    const pid = this.selectedProjectId();
    if (!pid || !this.canEditProject()) return;
    this.workspaceService.clearExecutionLogs(pid).subscribe({
      next: () => {
        this.executionLogs.set([]);
        this.showStatus('Execution history cleared');
      },
    });
  }

  openHistoryEntry(log: ExecutionLogDto): void {
    this.persistCurrentTabState();
    const tab = this.createBlankTab();
    tab.name = log.resolvedUrl;
    tab.method = log.method;
    tab.url = log.resolvedUrl;
    tab.response = {
      success: log.success,
      method: log.method,
      resolvedUrl: log.resolvedUrl,
      statusCode: log.statusCode,
      durationMs: log.durationMs,
      sizeBytes: log.sizeBytes,
      body: log.responseBody,
      error: log.error,
    };
    this.openTabs.update((tabs) => [...tabs, tab]);
    this.loadTabState(tab);
    this.activeRequestTab.set('response');
  }

  toggleFolder(folderId: string): void {
    this.expandedFolderIds.update((set) => {
      const next = new Set(set);
      if (next.has(folderId)) next.delete(folderId);
      else next.add(folderId);
      return next;
    });
  }

  selectApi(api: ApiEndpointDto): void {
    const existing = this.openTabs().find((t) => t.apiId === api.id);
    if (existing) {
      this.switchTab(existing.tabId);
      return;
    }

    this.persistCurrentTabState();
    const auth = (api.authConfig || {}) as Record<string, string>;
    const tab: RequestTabState = {
      tabId: 'tab-' + Math.random().toString(36).slice(2, 9),
      apiId: api.id,
      folderId: api.folderId,
      name: api.name,
      method: api.method,
      url: api.url,
      paramRows: this.mapToRows(api.queryParams),
      headerRows: this.mapToRows(api.headers),
      bodyText: api.body ?? '',
      authType: (auth['type'] as AuthType) || 'NONE',
      authToken: auth['token'] || '',
      authUsername: auth['username'] || '',
      authPassword: auth['password'] || '',
      authApiKeyName: auth['key'] || 'X-API-Key',
      authApiKeyValue: auth['value'] || '',
      authApiKeyIn: (auth['addTo'] as 'HEADER' | 'QUERY') || 'HEADER',
      dirty: false,
      response: null,
    };
    this.openTabs.update((tabs) => [...tabs, tab]);
    this.selectedApi.set(api);
    this.loadTabState(tab);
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
    this.addNewTab();
  }

  private buildAuthConfig(): Record<string, unknown> {
    const t = this.authType();
    if (t === 'BEARER') return { type: 'BEARER', token: this.authToken() };
    if (t === 'BASIC') return { type: 'BASIC', username: this.authUsername(), password: this.authPassword() };
    if (t === 'API_KEY') {
      return {
        type: 'API_KEY',
        key: this.authApiKeyName(),
        value: this.authApiKeyValue(),
        addTo: this.authApiKeyIn(),
      };
    }
    return { type: 'NONE' };
  }

  sendRequest(): void {
    const currentUrl = this.url().trim();
    if (!currentUrl) {
      this.showError('Please enter a request URL');
      return;
    }

    this.isSending.set(true);
    this.errorMessage.set(null);
    this.activeRequestTab.set('response');

    const headers = this.rowsToMap(this.headerRows());
    const queryParams = this.rowsToMap(this.paramRows());
    const envId = this.selectedEnvironmentId();
    const saved = this.selectedApi();
    const authCfg = this.buildAuthConfig();

    const adHocPayload = {
      method: this.method(),
      url: currentUrl,
      headers,
      queryParams,
      body: this.bodyText() || undefined,
      authConfig: authCfg,
      environmentId: envId,
      projectId: this.selectedProjectId(),
    };

    const obs = saved
      ? this.workspaceService.executeSavedApi(saved.id, {
          environmentId: envId,
          headerOverrides: headers,
          queryParamOverrides: queryParams,
          bodyOverride: this.bodyText() || undefined,
        })
      : this.workspaceService.sendAdHocRequest(adHocPayload);

    obs.subscribe({
      next: (res) => {
        this.executionResponse.set(res);
        this.persistCurrentTabState();
        this.isSending.set(false);
        this.loadHistory(this.selectedProjectId());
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
        authConfig: this.buildAuthConfig(),
      })
      .subscribe({
        next: (updated) => {
          this.selectedApi.set(updated);
          this.openTabs.update((tabs) =>
            tabs.map((t) => (t.tabId === this.activeTabId() ? { ...t, dirty: false, name: updated.name } : t)),
          );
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
        if (remaining.length > 0) this.selectProject(remaining[0].id);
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
        authConfig: this.buildAuthConfig(),
      })
      .subscribe({
        next: (created) => {
          this.showNewApiModal.set(false);
          this.newApiName.set('');
          this.loadApisForFolder(folderId);
          this.selectedApi.set(created);
          this.openTabs.update((tabs) =>
            tabs.map((t) =>
              t.tabId === this.activeTabId()
                ? { ...t, apiId: created.id, folderId: created.folderId, name: created.name, dirty: false }
                : t,
            ),
          );
          this.requestName.set(created.name);
          this.loadApiExtras(created.id);
          this.showStatus('API saved');
        },
        error: (err) => this.showError(err?.error?.message || 'Failed to create API'),
      });
  }

  deleteApi(api: ApiEndpointDto, event: Event): void {
    event.stopPropagation();
    if (!this.canEditProject()) return;
    this.workspaceService.deleteApi(api.id).subscribe({
      next: () => {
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

  openQuickEnvDrawer(missingVar: string | null = null): void {
    this.envQuickDrawerMissingVar.set(missingVar);
    this.showEnvQuickDrawer.set(true);
  }

  openInlineQuickAdd(varName: string): void {
    const trimmed = varName.trim();
    if (!trimmed) return;
    this.quickAddVarName.set(trimmed);
    this.quickAddVarValue.set('');
    this.quickAddEnvName.set(this.activeEnvironment()?.name || 'Default');
  }

  cancelInlineQuickAdd(): void {
    this.quickAddVarName.set(null);
    this.quickAddVarValue.set('');
  }

  submitInlineQuickAdd(): void {
    if (!this.canEditProject()) return;
    const projectId = this.selectedProjectId();
    const varName = this.quickAddVarName()?.trim();
    const varValue = this.quickAddVarValue();
    if (!projectId || !varName) return;

    const targetName = this.quickAddEnvName().trim() || 'Default';
    const env =
      this.activeEnvironment() ??
      this.environments().find((e) => e.name.toLowerCase() === targetName.toLowerCase()) ??
      null;
    if (env) {
      const updatedVars: Record<string, unknown> = { ...(env.variables || {}), [varName]: varValue };
      const nextDisabled = (env.disabledVariables || []).filter((k) => k !== varName);
      this.workspaceService
        .updateEnvironment(env.id, {
          name: env.name,
          variables: updatedVars,
          disabledVariables: nextDisabled,
          isDefault: env.isDefault,
        })
        .subscribe({
          next: (updated) => {
            this.environments.update((prev) => prev.map((e) => (e.id === updated.id ? updated : e)));
            this.selectedEnvironmentId.set(updated.id);
            this.cancelInlineQuickAdd();
            this.showStatus(`Added {{${varName}}} to ${updated.name}`);
          },
          error: (err) => this.showError(err?.error?.message || 'Failed to add environment variable'),
        });
    } else {
      this.workspaceService
        .createEnvironment({
          projectId,
          name: targetName,
          variables: { [varName]: varValue },
          isDefault: this.environments().length === 0,
        })
        .subscribe({
          next: (created) => {
            this.environments.update((prev) => [...prev, created]);
            this.selectedEnvironmentId.set(created.id);
            this.cancelInlineQuickAdd();
            this.showStatus(`Created "${created.name}" with {{${varName}}}`);
          },
          error: (err) => this.showError(err?.error?.message || 'Failed to create environment'),
        });
    }
  }

  enableEnvVariable(varName: string): void {
    if (!this.canEditProject()) return;
    const env = this.activeEnvironment();
    if (!env) return;
    const nextDisabled = (env.disabledVariables || []).filter((k) => k !== varName);
    this.workspaceService
      .updateEnvironment(env.id, {
        name: env.name,
        variables: env.variables,
        disabledVariables: nextDisabled,
        isDefault: env.isDefault,
      })
      .subscribe({
        next: (updated) => {
          this.environments.update((prev) => prev.map((e) => (e.id === updated.id ? updated : e)));
          this.showStatus(`Activated {{${varName}}} in ${updated.name}`);
        },
        error: (err) => this.showError(err?.error?.message || 'Failed to activate variable'),
      });
  }

  handleQuickDrawerSave(payload: {
    id: string | null;
    name: string;
    isDefault: boolean;
    variables: Record<string, string>;
    disabledVariables: string[];
  }): void {
    if (!this.canEditProject()) return;
    const projectId = this.selectedProjectId();
    if (!projectId) return;

    if (payload.id) {
      this.workspaceService
        .updateEnvironment(payload.id, {
          name: payload.name,
          variables: payload.variables,
          disabledVariables: payload.disabledVariables,
          isDefault: payload.isDefault,
        })
        .subscribe({
          next: (updated) => {
            this.environments.update((prev) =>
              prev.map((e) => {
                if (e.id === updated.id) return updated;
                return updated.isDefault ? { ...e, isDefault: false } : e;
              }),
            );
            this.showEnvQuickDrawer.set(false);
            this.showStatus(`Updated variables in ${updated.name}`);
          },
          error: (err) => this.showError(err?.error?.message || 'Failed to save variables'),
        });
    } else {
      this.workspaceService
        .createEnvironment({
          projectId,
          name: payload.name,
          variables: payload.variables,
          disabledVariables: payload.disabledVariables,
          isDefault: payload.isDefault,
        })
        .subscribe({
          next: (created) => {
            this.environments.update((prev) => [
              ...(created.isDefault ? prev.map((e) => ({ ...e, isDefault: false })) : prev),
              created,
            ]);
            this.selectedEnvironmentId.set(created.id);
            this.showEnvQuickDrawer.set(false);
            this.showStatus(`Created environment "${created.name}"`);
          },
          error: (err) => this.showError(err?.error?.message || 'Failed to create environment'),
        });
    }
  }

  // Export & Import Collection directly from Workbench
  exportActiveCollection(): void {
    const project = this.selectedProject();
    if (!project) {
      this.showError('Select a project first to export its collection');
      return;
    }
    this.workspaceService.exportCollection(project.id).subscribe({
      next: (data) => {
        const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `${project.name.toLowerCase().replace(/\s+/g, '-')}-postman.json`;
        a.click();
        URL.revokeObjectURL(url);
        this.showStatus(`Exported ${project.name} collection`);
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to export collection'),
    });
  }

  handleImportCollection(payload: { format: 'POSTMAN' | 'OPENAPI'; content: string }): void {
    const projectId = this.selectedProjectId();
    if (!projectId) {
      this.showError('Select a project first to import into');
      return;
    }
    this.workspaceService.importCollection(projectId, payload.format, payload.content).subscribe({
      next: (res) => {
        this.showImportModal.set(false);
        this.loadFolders(projectId);
        this.showStatus(`Imported ${res.foldersCreated} folder(s) and ${res.apisCreated} API(s)`);
      },
      error: (err) => this.showError(err?.error?.message || 'Import failed — check JSON format'),
    });
  }

  // Variable suggestions while typing {{ in Params, Headers, Body, Auth
  onFieldVarCheck(
    field: 'body' | 'param' | 'header' | 'authToken' | 'authApiKey',
    event: Event,
    index?: number,
    part?: 'key' | 'value',
  ): void {
    const el = event.target as HTMLInputElement | HTMLTextAreaElement;
    const cursor = el.selectionStart ?? el.value.length;
    const before = el.value.slice(0, cursor);
    const match = before.match(/\{\{\s*([a-zA-Z0-9_.-]*)$/);
    if (match) {
      this.fieldVarSuggest.set({ field, index, part, query: match[1] ?? '', cursor });
    } else {
      this.fieldVarSuggest.set(null);
    }
  }

  applyFieldSuggestion(varKey: string): void {
    const state = this.fieldVarSuggest();
    if (!state) return;

    const replaceAt = (text: string): string => {
      const before = text.slice(0, state.cursor);
      const start = before.lastIndexOf('{{');
      if (start < 0) return text + `{{${varKey}}}`;
      const after = text.slice(state.cursor);
      const hasClose = after.startsWith('}}');
      return text.slice(0, start) + `{{${varKey}}}` + (hasClose ? after.slice(2) : after);
    };

    if (state.field === 'body') {
      this.bodyText.set(replaceAt(this.bodyText()));
    } else if (state.field === 'authToken') {
      this.authToken.set(replaceAt(this.authToken()));
    } else if (state.field === 'authApiKey') {
      this.authApiKeyValue.set(replaceAt(this.authApiKeyValue()));
    } else if (state.field === 'param' && state.index !== undefined && state.part) {
      this.paramRows.update((rows) =>
        rows.map((r, i) =>
          i === state.index ? { ...r, [state.part!]: replaceAt(r[state.part!]) } : r,
        ),
      );
    } else if (state.field === 'header' && state.index !== undefined && state.part) {
      this.headerRows.update((rows) =>
        rows.map((r, i) =>
          i === state.index ? { ...r, [state.part!]: replaceAt(r[state.part!]) } : r,
        ),
      );
    }
    this.markDirty();
    this.fieldVarSuggest.set(null);
  }

  editEnvironment(env: EnvironmentDto): void {
    if (!this.canEditProject()) return;
    this.editingEnvId.set(env.id);
    this.envFormName.set(env.name);
    this.envFormDefault.set(env.isDefault);
    const disabled = new Set(env.disabledVariables || []);
    const entries = Object.entries(env.variables || {}).map(([key, val]) => ({
      key,
      value: val != null ? String(val) : '',
      enabled: !disabled.has(key),
    }));
    this.envFormVars.set(entries.length > 0 ? entries : [{ key: '', value: '', enabled: true }]);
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

    const variables: Record<string, string> = {};
    const disabledVariables: string[] = [];
    for (const row of this.envFormVars()) {
      const k = row.key.trim();
      if (k) {
        variables[k] = row.value;
        if (!row.enabled) disabledVariables.push(k);
      }
    }

    const editId = this.editingEnvId();
    if (editId) {
      this.workspaceService
        .updateEnvironment(editId, {
          name,
          variables,
          disabledVariables,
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
          variables,
          disabledVariables,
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

    this.workspaceService.createScript({ apiId: api.id, type: this.newScriptType(), content }).subscribe({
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
      next: (updated) => this.scripts.update((prev) => prev.map((s) => (s.id === updated.id ? updated : s))),
    });
  }

  deleteScript(scriptId: string): void {
    if (!this.canEditProject()) return;
    this.workspaceService.deleteScript(scriptId).subscribe({
      next: () => this.scripts.update((prev) => prev.filter((s) => s.id !== scriptId)),
    });
  }

  // Test Cases CRUD
  addTestCase(): void {
    if (!this.canEditProject()) return;
    const api = this.selectedApi();
    const name = this.newTestCaseName().trim();
    if (!api || !name) return;

    this.workspaceService
      .createTestCase({ apiId: api.id, name, expectedStatus: this.newTestCaseStatus() })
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
      next: (updated) => this.testCases.update((prev) => prev.map((t) => (t.id === updated.id ? updated : t))),
    });
  }

  deleteTestCase(testCaseId: string): void {
    if (!this.canEditProject()) return;
    this.workspaceService.deleteTestCase(testCaseId).subscribe({
      next: () => this.testCases.update((prev) => prev.filter((t) => t.id !== testCaseId)),
    });
  }

  addRow(target: 'params' | 'headers' | 'env'): void {
    const row: KeyValuePair = { key: '', value: '', enabled: true };
    if (target === 'params') this.paramRows.update((r) => [...r, row]);
    else if (target === 'headers') this.headerRows.update((r) => [...r, row]);
    else this.envFormVars.update((r) => [...r, row]);
    this.markDirty();
  }

  removeRow(target: 'params' | 'headers' | 'env', index: number): void {
    if (target === 'params') this.paramRows.update((r) => r.filter((_, i) => i !== index));
    else if (target === 'headers') this.headerRows.update((r) => r.filter((_, i) => i !== index));
    else this.envFormVars.update((r) => r.filter((_, i) => i !== index));
    this.markDirty();
  }

  formatBodyJson(): void {
    try {
      const parsed = JSON.parse(this.bodyText());
      this.bodyText.set(JSON.stringify(parsed, null, 2));
    } catch {
      this.showError('Body is not valid JSON');
    }
  }

  copyText(text: string, label: string): void {
    if (navigator?.clipboard) {
      navigator.clipboard.writeText(text);
      this.showStatus(`${label} copied`);
    }
  }

  downloadResponse(): void {
    const body = this.formattedResponseBody();
    if (!body) return;
    const blob = new Blob([body], { type: 'application/json' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = 'response.json';
    a.click();
    URL.revokeObjectURL(url);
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
