import { CommonModule } from '@angular/common';
import { Component, HostListener, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ActivityAuditLogDto,
  ApiEndpointDto,
  EnvironmentDto,
  HttpMethod,
  KeyValuePair,
  ProjectDto,
  ProjectMemberRole,
  WorkflowDto,
  WorkflowExecutionResponse,
  WorkflowMonitorDto,
  WorkflowStepPayload,
} from '../../core/models/workspace.models';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';

interface EditableWorkflowStep {
  apiId: string;
  apiName: string;
  apiMethod: HttpMethod;
  apiUrl: string;
  enabled: boolean;
  delayMs: number;
  expectedStatus: number | null;
  continueOnError: boolean;
  bodyOverride: string;
  extractPairs: KeyValuePair[];
  expanded: boolean;
}

@Component({
  selector: 'app-workflows-page',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './workflows-page.component.html',
})
export class WorkflowsPageComponent implements OnInit {
  private readonly workspaceService = inject(WorkspaceService);
  readonly authService = inject(AuthService);

  readonly projects = signal<ProjectDto[]>([]);
  readonly selectedProjectId = signal<string | null>(null);
  readonly currentRole = signal<ProjectMemberRole | null>(null);
  readonly environments = signal<EnvironmentDto[]>([]);
  readonly projectApis = signal<ApiEndpointDto[]>([]);
  readonly workflows = signal<WorkflowDto[]>([]);
  readonly selectedWorkflowId = signal<string | null>(null);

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

  // Monitors State
  readonly showMonitorsModal = signal<boolean>(false);
  readonly monitors = signal<WorkflowMonitorDto[]>([]);
  readonly monitorName = signal<string>('Health Check Monitor');
  readonly monitorCron = signal<string>('0 */5 * * * *');
  readonly monitorEmail = signal<string>('');

  // Workflow Change History Drawer
  readonly showWorkflowHistoryDrawer = signal<boolean>(false);
  readonly workflowHistoryLogs = signal<ActivityAuditLogDto[]>([]);

  // Status Feedback
  readonly statusMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);

  readonly canEdit = computed(() => {
    const r = this.currentRole();
    return r === 'OWNER' || r === 'EDITOR' || r === 'MEMBER' || this.authService.isSuperAdmin();
  });

  readonly finalVariableEntries = computed(() => {
    const vars = this.executionResult()?.finalVariables;
    if (!vars) return [];
    return Object.entries(vars).map(([key, value]) => ({
      key,
      value: value != null ? String(value) : '',
    }));
  });

  ngOnInit(): void {
    this.workspaceService.getMyProjects().subscribe({
      next: (list) => {
        this.projects.set(list);
        const preferred = this.workspaceService.activeProjectId();
        const target = list.find((p) => p.id === preferred)?.id ?? list[0]?.id ?? null;
        if (target) this.selectProject(target);
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to load projects'),
    });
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

  selectProject(projectId: string): void {
    this.selectedProjectId.set(projectId);
    this.workspaceService.activeProjectId.set(projectId);
    this.projectApis.set([]);
    this.workflows.set([]);
    this.selectedWorkflowId.set(null);
    this.executionResult.set(null);
    this.newWorkflowDraft();

    const userId = this.authService.currentUser()?.id;
    if (userId) {
      this.workspaceService.getProjectMembers(projectId).subscribe({
        next: (members) => {
          const me = members.find((m) => m.userId === userId);
          this.currentRole.set(me ? me.role : null);
        },
      });
    }

    this.workspaceService.getEnvironments(projectId).subscribe({
      next: (envs) => {
        this.environments.set(envs);
        const def = envs.find((e) => e.isDefault);
        this.workflowEnvId.set(def ? def.id : null);
      },
    });

    this.workspaceService.getFolders(projectId).subscribe({
      next: (folders) => {
        folders.forEach((f) => {
          this.workspaceService.getApisByFolder(f.id).subscribe({
            next: (apis) => {
              this.projectApis.update((prev) => [...prev, ...apis]);
              if (!this.apiToAddId() && apis.length > 0) {
                this.apiToAddId.set(apis[0].id);
              }
            },
          });
        });
      },
    });

    this.loadWorkflows(projectId);
    this.loadMonitors(projectId);
  }

  loadMonitors(projectId: string): void {
    this.workspaceService.getMonitorsByProject(projectId).subscribe({
      next: (list) => this.monitors.set(list),
      error: () => this.monitors.set([]),
    });
  }

  createMonitor(): void {
    if (!this.canEdit()) return;
    const wfId = this.selectedWorkflowId();
    const projectId = this.selectedProjectId();
    const name = this.monitorName().trim();
    const cron = this.monitorCron().trim();
    if (!wfId || !projectId || !name || !cron) {
      this.showError('Select a workflow and enter monitor name + cron expression');
      return;
    }

    this.workspaceService
      .createMonitor({
        workflowId: wfId,
        name,
        cronExpression: cron,
        alertEmail: this.monitorEmail().trim() || undefined,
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
    });
  }

  deleteMonitor(id: string): void {
    if (!this.canEdit()) return;
    this.workspaceService.deleteMonitor(id).subscribe({
      next: () => this.monitors.update((prev) => prev.filter((x) => x.id !== id)),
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

  loadWorkflows(projectId: string): void {
    this.workspaceService.getWorkflowsByProject(projectId).subscribe({
      next: (list) => {
        this.workflows.set(list);
        if (list.length > 0 && !this.selectedWorkflowId()) {
          this.selectWorkflow(list[0]);
        }
      },
      error: (err) => this.showError(err?.error?.message || 'Failed to load workflows'),
    });
  }

  newWorkflowDraft(): void {
    this.selectedWorkflowId.set(null);
    this.workflowName.set('New API Execution Workflow');
    this.workflowDesc.set('');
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

  moveStep(index: number, delta: number): void {
    if (!this.canEdit()) return;
    const target = index + delta;
    const list = [...this.steps()];
    if (target < 0 || target >= list.length) return;
    const [item] = list.splice(index, 1);
    list.splice(target, 0, item);
    this.steps.set(list);
  }

  removeStep(index: number): void {
    if (!this.canEdit()) return;
    this.steps.update((prev) => prev.filter((_, i) => i !== index));
  }

  addExtractPair(step: EditableWorkflowStep): void {
    step.extractPairs.push({ key: '', value: '', enabled: true });
  }

  removeExtractPair(step: EditableWorkflowStep, idx: number): void {
    step.extractPairs.splice(idx, 1);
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
    if (existingId) {
      this.workspaceService
        .updateWorkflow(existingId, {
          name,
          description: this.workflowDesc().trim() || undefined,
          environmentId: this.workflowEnvId(),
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
          environmentId: this.workflowEnvId(),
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

  objectEntries(obj?: Record<string, unknown> | null): { key: string; value: string }[] {
    if (!obj) return [];
    return Object.entries(obj).map(([key, v]) => ({ key, value: v != null ? String(v) : '' }));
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
