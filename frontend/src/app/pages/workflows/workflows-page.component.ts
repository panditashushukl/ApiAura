import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  HostListener,
  OnDestroy,
  OnInit,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ActivityAuditLogDto,
  ApiEndpointDto,
  EnvironmentDto,
  ProjectDto,
  ProjectMemberRole,
  WorkflowDto,
  WorkflowExecutionResponse,
  WorkflowMonitorDto,
  WorkflowStepPayload,
} from '../../core/models/workspace.models';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';
import { EmptyStateComponent } from '../../shared/ui/empty-state.component';
import { BreadcrumbItem, PageHeaderComponent } from '../../shared/ui/page-header.component';
import { StatusBannerComponent } from '../../shared/ui/status-banner.component';
import { WorkflowExecutionReportComponent } from './components/workflow-execution-report.component';
import { WorkflowMonitorsModalComponent } from './components/workflow-monitors-modal.component';
import { WorkflowSidebarComponent } from './components/workflow-sidebar.component';
import { WorkflowStepCardComponent } from './components/workflow-step-card.component';
import { EditableWorkflowStep, createStepLocalId } from './components/workflow-step.model';

@Component({
  selector: 'app-workflows-page',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    PageHeaderComponent,
    StatusBannerComponent,
    EmptyStateComponent,
    WorkflowSidebarComponent,
    WorkflowStepCardComponent,
    WorkflowExecutionReportComponent,
    WorkflowMonitorsModalComponent,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './workflows-page.component.html',
})
export class WorkflowsPageComponent implements OnInit, OnDestroy {
  private readonly workspaceService = inject(WorkspaceService);
  readonly authService = inject(AuthService);

  private projectLoadSeq = 0;
  private statusTimer: ReturnType<typeof setTimeout> | null = null;
  private errorTimer: ReturnType<typeof setTimeout> | null = null;

  readonly breadcrumbs: BreadcrumbItem[] = [
    { label: 'Platform', route: '/workspace' },
    { label: 'Automation' },
    { label: 'Workflows' },
  ];

  readonly projects = signal<ProjectDto[]>([]);
  readonly selectedProjectId = signal<string | null>(null);
  readonly currentRole = signal<ProjectMemberRole | null>(null);
  readonly environments = signal<EnvironmentDto[]>([]);
  readonly projectApis = signal<ApiEndpointDto[]>([]);
  readonly workflows = signal<WorkflowDto[]>([]);
  readonly selectedWorkflowId = signal<string | null>(null);
  readonly isLoadingApis = signal<boolean>(false);

  // Builder Form State
  readonly workflowName = signal<string>('New API Execution Workflow');
  readonly workflowDesc = signal<string>('');
  readonly workflowEnvId = signal<string | null>(null);
  readonly stopOnFailure = signal<boolean>(true);
  readonly steps = signal<EditableWorkflowStep[]>([]);
  readonly apiToAddId = signal<string | null>(null);

  // Runner State
  readonly isRunning = signal<boolean>(false);
  readonly executionResult = signal<WorkflowExecutionResponse | null>(null);
  readonly isFullScreen = signal<boolean>(false);

  // Monitors & History State
  readonly showMonitorsModal = signal<boolean>(false);
  readonly monitors = signal<WorkflowMonitorDto[]>([]);
  readonly showWorkflowHistoryDrawer = signal<boolean>(false);
  readonly workflowHistoryLogs = signal<ActivityAuditLogDto[]>([]);

  // Status Feedback
  readonly statusMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);

  readonly activeProjectName = computed(() => {
    const id = this.selectedProjectId();
    return this.projects().find((p) => p.id === id)?.name ?? null;
  });

  readonly headerBadge = computed(() => {
    const role = this.currentRole();
    const project = this.activeProjectName();
    if (project && role) return `${project} · ${role}`;
    return role ?? project ?? null;
  });

  readonly canEdit = computed(() => {
    const r = this.currentRole();
    return r === 'OWNER' || r === 'EDITOR' || r === 'MEMBER' || this.authService.isSuperAdmin();
  });

  constructor() {
    // Keep page synchronized with the global TopBar project switcher.
    effect(() => {
      const globalId = this.workspaceService.activeProjectId();
      if (globalId && globalId !== this.selectedProjectId()) {
        this.selectProject(globalId);
      }
    });
  }

  ngOnInit(): void {
    this.workspaceService.getMyProjects().subscribe({
      next: (list) => {
        this.projects.set(list);
        const preferred = this.workspaceService.activeProjectId();
        const target = list.find((p) => p.id === preferred)?.id ?? list[0]?.id ?? null;
        if (target && target !== this.selectedProjectId()) {
          this.selectProject(target);
        }
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to load projects'),
    });
  }

  ngOnDestroy(): void {
    if (this.statusTimer) clearTimeout(this.statusTimer);
    if (this.errorTimer) clearTimeout(this.errorTimer);
  }

  @HostListener('window:keydown.escape')
  onEscapeKey(): void {
    if (this.showWorkflowHistoryDrawer()) {
      this.showWorkflowHistoryDrawer.set(false);
    } else if (this.showMonitorsModal()) {
      this.showMonitorsModal.set(false);
    } else if (this.isFullScreen()) {
      this.isFullScreen.set(false);
    }
  }

  toggleFullScreen(): void {
    this.isFullScreen.update((v) => !v);
  }

  dismissBanners(): void {
    this.statusMessage.set(null);
    this.errorMessage.set(null);
  }

  onMobileProjectChange(projectId: string): void {
    if (!projectId) return;
    this.workspaceService.activeProjectId.set(projectId);
  }

  selectProject(projectId: string): void {
    const seq = ++this.projectLoadSeq;
    this.selectedProjectId.set(projectId);
    if (this.workspaceService.activeProjectId() !== projectId) {
      this.workspaceService.activeProjectId.set(projectId);
    }

    this.projectApis.set([]);
    this.apiToAddId.set(null);
    this.environments.set([]);
    this.workflows.set([]);
    this.monitors.set([]);
    this.selectedWorkflowId.set(null);
    this.executionResult.set(null);
    this.currentRole.set(null);
    this.isLoadingApis.set(true);
    this.newWorkflowDraft();

    const userId = this.authService.currentUser()?.id;
    if (userId) {
      this.workspaceService.getProjectMembers(projectId).subscribe({
        next: (members) => {
          if (seq !== this.projectLoadSeq) return;
          const me = members.find((m) => m.userId === userId);
          this.currentRole.set(me ? me.role : null);
        },
        error: () => {
          if (seq === this.projectLoadSeq) this.currentRole.set(null);
        },
      });
    }

    this.workspaceService.getEnvironments(projectId).subscribe({
      next: (envs) => {
        if (seq !== this.projectLoadSeq) return;
        this.environments.set(envs);
        if (!this.selectedWorkflowId()) {
          const def = envs.find((e) => e.isDefault);
          this.workflowEnvId.set(def ? def.id : null);
        }
      },
      error: () => {
        if (seq === this.projectLoadSeq) this.environments.set([]);
      },
    });

    // Single project-level API fetch (no N+1 folder loop, guarded against stale project switches).
    this.workspaceService.getApisByProject(projectId).subscribe({
      next: (apis) => {
        if (seq !== this.projectLoadSeq) return;
        this.projectApis.set(apis);
        this.apiToAddId.set(apis[0]?.id ?? null);
        this.isLoadingApis.set(false);
      },
      error: () => {
        if (seq !== this.projectLoadSeq) return;
        this.projectApis.set([]);
        this.isLoadingApis.set(false);
      },
    });

    this.loadWorkflows(projectId, seq);
    this.loadMonitors(projectId, seq);
  }

  loadMonitors(projectId: string, seq = this.projectLoadSeq): void {
    this.workspaceService.getMonitorsByProject(projectId).subscribe({
      next: (list) => {
        if (seq === this.projectLoadSeq) this.monitors.set(list);
      },
      error: () => {
        if (seq === this.projectLoadSeq) this.monitors.set([]);
      },
    });
  }

  handleCreateMonitor(payload: { name: string; cronExpression: string; alertEmail?: string }): void {
    if (!this.canEdit()) return;
    const wfId = this.selectedWorkflowId();
    if (!wfId) {
      this.showError('Select or save a workflow before scheduling a monitor');
      return;
    }

    this.workspaceService
      .createMonitor({
        workflowId: wfId,
        name: payload.name,
        cronExpression: payload.cronExpression,
        alertEmail: payload.alertEmail,
      })
      .subscribe({
        next: (created) => {
          this.monitors.update((prev) => [created, ...prev]);
          this.showStatus('Monitor scheduled');
        },
        error: (err) => this.showError(err?.error?.message || 'Failed to schedule monitor'),
      });
  }

  toggleMonitor(m: WorkflowMonitorDto): void {
    if (!this.canEdit()) return;
    this.workspaceService.toggleMonitor(m.id, !m.enabled).subscribe({
      next: (updated) => {
        this.monitors.update((prev) => prev.map((x) => (x.id === updated.id ? updated : x)));
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to toggle monitor'),
    });
  }

  deleteMonitor(id: string): void {
    if (!this.canEdit()) return;
    this.workspaceService.deleteMonitor(id).subscribe({
      next: () => {
        this.monitors.update((prev) => prev.filter((x) => x.id !== id));
        this.showStatus('Monitor deleted');
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to delete monitor'),
    });
  }

  openWorkflowHistory(): void {
    const wfId = this.selectedWorkflowId();
    if (!wfId) return;
    this.showWorkflowHistoryDrawer.set(true);
    this.workspaceService.getEntityAuditLogs('WORKFLOW', wfId, 0, 25).subscribe({
      next: (page) => this.workflowHistoryLogs.set(page.content),
      error: () => this.workflowHistoryLogs.set([]),
    });
  }

  loadWorkflows(projectId: string, seq = this.projectLoadSeq): void {
    this.workspaceService.getWorkflowsByProject(projectId).subscribe({
      next: (list) => {
        if (seq !== this.projectLoadSeq) return;
        this.workflows.set(list);
        if (list.length > 0 && !this.selectedWorkflowId()) {
          this.selectWorkflow(list[0]);
        }
      },
      error: (err) => {
        if (seq === this.projectLoadSeq) {
          this.showError(err?.error?.message || 'Failed to load workflows');
        }
      },
    });
  }

  newWorkflowDraft(): void {
    this.selectedWorkflowId.set(null);
    this.workflowName.set('New API Execution Workflow');
    this.workflowDesc.set('');
    const def = this.environments().find((e) => e.isDefault);
    this.workflowEnvId.set(def ? def.id : null);
    this.stopOnFailure.set(true);
    this.steps.set([]);
    this.executionResult.set(null);
  }

  selectWorkflow(wf: WorkflowDto): void {
    this.selectedWorkflowId.set(wf.id);
    this.workflowName.set(wf.name);
    this.workflowDesc.set(wf.description ?? '');
    this.workflowEnvId.set(wf.environmentId ?? null);
    this.stopOnFailure.set(wf.stopOnFailure);
    this.executionResult.set(null);

    this.steps.set(
      (wf.steps || []).map((s) => ({
        localId: createStepLocalId(),
        apiId: s.apiId,
        apiName: s.apiName,
        apiMethod: s.apiMethod,
        apiUrl: s.apiUrl,
        enabled: s.enabled,
        delayMs: s.delayMs ?? 0,
        expectedStatus: s.expectedStatus ?? null,
        continueOnError: s.continueOnError,
        bodyOverride: s.bodyOverride ?? '',
        extractPairs: s.extractVariables
          ? Object.entries(s.extractVariables).map(([key, value]) => ({
              key,
              value: String(value ?? ''),
              enabled: true,
            }))
          : [],
        expanded: false,
      })),
    );
  }

  addSelectedApiStep(): void {
    if (!this.canEdit()) return;
    const apiId = this.apiToAddId();
    const api = this.projectApis().find((a) => a.id === apiId);
    if (!api) return;

    this.steps.update((prev) => [
      ...prev,
      {
        localId: createStepLocalId(),
        apiId: api.id,
        apiName: api.name,
        apiMethod: api.method,
        apiUrl: api.url,
        enabled: true,
        delayMs: 0,
        expectedStatus: 200,
        continueOnError: false,
        bodyOverride: '',
        extractPairs: [],
        expanded: false,
      },
    ]);
  }

  updateStep(index: number, updated: EditableWorkflowStep): void {
    this.steps.update((prev) => prev.map((step, i) => (i === index ? updated : step)));
  }

  moveStep(index: number, delta: number): void {
    if (!this.canEdit()) return;
    const target = index + delta;
    const list = [...this.steps()];
    if (target < 0 || target >= list.length) return;
    const [item] = list.splice(index, 1);
    list.splice(target, 0, item);
    this.steps.set(list);
  }

  duplicateStep(index: number): void {
    if (!this.canEdit()) return;
    const source = this.steps()[index];
    if (!source) return;
    const copy: EditableWorkflowStep = {
      ...source,
      localId: createStepLocalId(),
      extractPairs: source.extractPairs.map((pair) => ({ ...pair })),
      expanded: false,
    };
    this.steps.update((prev) => [
      ...prev.slice(0, index + 1),
      copy,
      ...prev.slice(index + 1),
    ]);
  }

  removeStep(index: number): void {
    if (!this.canEdit()) return;
    this.steps.update((prev) => prev.filter((_, i) => i !== index));
  }

  saveWorkflow(): void {
    if (!this.canEdit()) return;
    const projectId = this.selectedProjectId();
    const name = this.workflowName().trim();
    if (!projectId || !name) {
      this.showError('Workflow name is required');
      return;
    }

    const stepPayloads: WorkflowStepPayload[] = this.steps().map((s, idx) => {
      const extractVariables: Record<string, string> = {};
      s.extractPairs.forEach((p) => {
        if (p.key.trim() && p.value.trim()) {
          extractVariables[p.key.trim()] = p.value.trim();
        }
      });

      return {
        apiId: s.apiId,
        stepOrder: idx,
        enabled: s.enabled,
        delayMs: s.delayMs || 0,
        expectedStatus: s.expectedStatus ?? null,
        extractVariables: Object.keys(extractVariables).length > 0 ? extractVariables : undefined,
        bodyOverride: s.bodyOverride.trim() ? s.bodyOverride : undefined,
        continueOnError: s.continueOnError,
      };
    });

    const existingId = this.selectedWorkflowId();
    const envId = this.workflowEnvId();

    if (existingId) {
      this.workspaceService
        .updateWorkflow(existingId, {
          name,
          description: this.workflowDesc().trim() || undefined,
          environmentId: envId,
          clearEnvironment: envId === null ? true : undefined,
          stopOnFailure: this.stopOnFailure(),
          steps: stepPayloads,
        })
        .subscribe({
          next: (updated) => {
            this.workflows.update((prev) => prev.map((w) => (w.id === updated.id ? updated : w)));
            this.selectWorkflow(updated);
            this.showStatus('Workflow updated');
          },
          error: (err) => this.showError(err?.error?.message || 'Failed to update workflow'),
        });
    } else {
      this.workspaceService
        .createWorkflow({
          projectId,
          name,
          description: this.workflowDesc().trim() || undefined,
          environmentId: envId,
          stopOnFailure: this.stopOnFailure(),
          steps: stepPayloads,
        })
        .subscribe({
          next: (created) => {
            this.workflows.update((prev) => [created, ...prev]);
            this.selectWorkflow(created);
            this.showStatus('Workflow created');
          },
          error: (err) => this.showError(err?.error?.message || 'Failed to create workflow'),
        });
    }
  }

  deleteWorkflow(wfId: string, event: Event): void {
    event.stopPropagation();
    if (!this.canEdit()) return;
    this.workspaceService.deleteWorkflow(wfId).subscribe({
      next: () => {
        this.workflows.update((prev) => prev.filter((w) => w.id !== wfId));
        if (this.selectedWorkflowId() === wfId) {
          this.newWorkflowDraft();
        }
        this.showStatus('Workflow deleted');
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to delete workflow'),
    });
  }

  runWorkflow(): void {
    const wfId = this.selectedWorkflowId();
    if (!wfId) {
      this.showError('Save the workflow first before executing');
      return;
    }

    this.isRunning.set(true);
    this.errorMessage.set(null);

    this.workspaceService
      .executeWorkflow(wfId, {
        environmentId: this.workflowEnvId(),
        stopOnFailure: this.stopOnFailure(),
      })
      .subscribe({
        next: (res) => {
          this.executionResult.set(res);
          this.isRunning.set(false);
        },
        error: (err) => {
          this.isRunning.set(false);
          this.showError(err?.error?.message || 'Workflow execution failed');
        },
      });
  }

  private showStatus(msg: string): void {
    this.statusMessage.set(msg);
    if (this.statusTimer) clearTimeout(this.statusTimer);
    this.statusTimer = setTimeout(() => this.statusMessage.set(null), 3000);
  }

  private showError(msg: string): void {
    this.errorMessage.set(msg);
    if (this.errorTimer) clearTimeout(this.errorTimer);
    this.errorTimer = setTimeout(() => this.errorMessage.set(null), 5000);
  }
}
