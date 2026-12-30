import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  HostListener,
  OnInit,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  EnvironmentDto,
  KeyValuePair,
  ProjectDto,
  ProjectMemberRole,
} from '../../core/models/workspace.models';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';
import { EmptyStateComponent } from '../../shared/ui/empty-state.component';
import { BreadcrumbItem, PageHeaderComponent } from '../../shared/ui/page-header.component';
import { StatusBannerComponent } from '../../shared/ui/status-banner.component';

@Component({
  selector: 'app-environments-page',
  standalone: true,
  imports: [CommonModule, FormsModule, PageHeaderComponent, StatusBannerComponent, EmptyStateComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="h-full flex flex-col bg-app overflow-y-auto">
      <app-page-header
        title="Environments"
        [subtitle]="'Configure reusable variables ({{baseUrl}}, tokens) for the active project.'"
        icon="⚙"
        [badge]="headerBadge()"
        [breadcrumbs]="breadcrumbs"
      >
        <select
          [ngModel]="selectedProjectId()"
          (ngModelChange)="onMobileProjectChange($event)"
          aria-label="Select active project"
          class="input-aura sm:hidden px-3 py-2 text-xs font-semibold max-w-[180px]"
        >
          @for (proj of projects(); track proj.id) {
            <option [value]="proj.id">{{ proj.name }}</option>
          }
        </select>

        @if (canEdit()) {
          <button
            type="button"
            (click)="openCreate()"
            class="btn-bhagwa px-4 py-2 text-xs rounded-xl shadow-sm cursor-pointer"
          >
            + New Environment
          </button>
        }
      </app-page-header>

      <app-status-banner
        [successMessage]="statusMessage()"
        [errorMessage]="errorMessage()"
        (dismiss)="statusMessage.set(null); errorMessage.set(null)"
      ></app-status-banner>

      <div class="p-4 sm:p-6 max-w-6xl w-full mx-auto space-y-5">
        @if (environments().length === 0) {
          <app-empty-state
            icon="⚙"
            title="No environments yet"
            message="Define base URLs, API keys, and tokens once to reuse across Requests, Test Cases, and Workflows."
            [actionLabel]="canEdit() ? '+ New Environment' : ''"
            (actionClick)="openCreate()"
          ></app-empty-state>
        } @else {
          <div class="grid grid-cols-1 md:grid-cols-2 gap-4">
            @for (env of environments(); track env.id) {
              <div class="bg-surface border border-app rounded-2xl p-5 space-y-3">
                <div class="flex flex-wrap items-center justify-between gap-2">
                  <div class="flex items-center gap-2 min-w-0">
                    <h2 class="text-sm font-bold text-main truncate">{{ env.name }}</h2>
                    @if (env.isDefault) {
                      <span class="text-[10px] font-bold px-2 py-0.5 rounded-full bg-bhagwa-500/10 text-bhagwa border border-bhagwa-500/25 shrink-0">
                        Default
                      </span>
                    }
                  </div>
                  @if (canEdit()) {
                    <div class="flex items-center gap-2 shrink-0">
                      <button
                        type="button"
                        (click)="openEdit(env)"
                        class="btn-secondary px-2.5 py-1 text-xs rounded-lg cursor-pointer"
                      >
                        Edit
                      </button>
                      <button
                        type="button"
                        (click)="deleteEnv(env.id)"
                        class="px-2.5 py-1 text-xs font-semibold bg-rose-500/10 hover:bg-rose-500/20 border border-rose-500/25 rounded-lg text-rose-600 dark:text-rose-400 cursor-pointer"
                      >
                        Delete
                      </button>
                    </div>
                  }
                </div>

                <div class="bg-subtle border border-subtle rounded-xl p-3 space-y-1.5">
                  @for (entry of objectEntries(env.variables); track entry.key) {
                    <div class="flex items-center justify-between gap-3 text-xs font-mono" [class.opacity-55]="isVarDisabled(env, entry.key)">
                      <div class="flex items-center gap-1.5 min-w-0">
                        <span
                          class="font-semibold truncate"
                          [class.line-through]="isVarDisabled(env, entry.key)"
                          [ngClass]="isVarDisabled(env, entry.key) ? 'text-muted' : 'env-var-highlight-resolved px-1'"
                        >{{ entry.key }}</span>
                        @if (isVarDisabled(env, entry.key)) {
                          <span class="text-[9px] font-bold uppercase px-1.5 py-0.5 rounded bg-muted text-muted border border-app shrink-0">Off</span>
                        }
                      </div>
                      <span class="text-secondary truncate max-w-[60%]">{{ entry.value }}</span>
                    </div>
                  } @empty {
                    <p class="text-xs text-muted">No variables defined.</p>
                  }
                </div>
              </div>
            }
          </div>
        }
      </div>

      @if (showModal() && canEdit()) {
        <div
          class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="env-modal-title"
          (click)="showModal.set(false)"
        >
          <div
            class="w-full max-w-lg bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-2xl max-h-[85vh] overflow-y-auto"
            (click)="$event.stopPropagation()"
          >
            <div class="flex items-center justify-between border-b border-subtle pb-3">
              <h2 id="env-modal-title" class="text-base font-bold text-main">
                {{ editingId() ? 'Edit Environment' : 'New Environment' }}
              </h2>
              <button
                type="button"
                (click)="showModal.set(false)"
                class="btn-secondary w-8 h-8 rounded-lg flex items-center justify-center text-xs cursor-pointer"
                aria-label="Close environment modal"
              >
                ✕
              </button>
            </div>
            <input
              type="text"
              [ngModel]="formName()"
              (ngModelChange)="formName.set($event)"
              placeholder="Environment Name (e.g. Localhost, Staging, Prod)"
              class="input-aura w-full px-3.5 py-2 text-xs"
            />
            <label class="flex items-center gap-2 text-xs text-secondary cursor-pointer select-none">
              <input
                type="checkbox"
                class="w-4 h-4 rounded cursor-pointer"
                [ngModel]="formDefault()"
                (ngModelChange)="formDefault.set($event)"
              />
              Set as default environment
            </label>
            <div class="space-y-2">
              <div class="flex items-center justify-between">
                <span class="text-xs font-semibold text-secondary">Variables</span>
                <button
                  type="button"
                  (click)="addVarRow()"
                  class="text-xs font-semibold text-bhagwa hover:underline cursor-pointer"
                >
                  + Add Variable
                </button>
              </div>
              @for (row of formVars(); track $index) {
                <div class="flex items-center gap-2" [class.opacity-60]="!row.enabled">
                  <input
                    type="checkbox"
                    [(ngModel)]="row.enabled"
                    class="w-4 h-4 rounded cursor-pointer shrink-0"
                    [title]="row.enabled ? 'Active — click to deactivate' : 'Inactive — click to activate'"
                  />
                  <input
                    type="text"
                    [(ngModel)]="row.key"
                    placeholder="Key"
                    class="input-aura flex-1 px-3 py-1.5 text-xs font-mono"
                    [class.line-through]="!row.enabled"
                  />
                  <input
                    type="text"
                    [(ngModel)]="row.value"
                    placeholder="Value"
                    class="input-aura flex-1 px-3 py-1.5 text-xs font-mono"
                  />
                  <button
                    type="button"
                    (click)="removeVarRow($index)"
                    class="text-xs text-rose-600 dark:text-rose-400 hover:bg-rose-500/10 rounded-lg px-2 py-1 cursor-pointer"
                    aria-label="Remove variable row"
                  >
                    ✕
                  </button>
                </div>
              }
            </div>
            <div class="flex justify-end gap-2 pt-2">
              <button
                type="button"
                (click)="showModal.set(false)"
                class="btn-secondary px-4 py-2 text-xs rounded-xl cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                [disabled]="!formName().trim()"
                (click)="save()"
                class="btn-bhagwa px-4 py-2 text-xs rounded-xl cursor-pointer"
              >
                {{ editingId() ? 'Save Changes' : 'Create' }}
              </button>
            </div>
          </div>
        </div>
      }
    </div>
  `,
})
export class EnvironmentsPageComponent implements OnInit {
  private readonly workspaceService = inject(WorkspaceService);
  private readonly authService = inject(AuthService);

  private projectLoadSeq = 0;

  readonly breadcrumbs: BreadcrumbItem[] = [
    { label: 'Platform', route: '/workspace' },
    { label: 'Configuration' },
    { label: 'Environments' },
  ];

  readonly projects = signal<ProjectDto[]>([]);
  readonly selectedProjectId = signal<string | null>(null);
  readonly currentRole = signal<ProjectMemberRole | null>(null);
  readonly environments = signal<EnvironmentDto[]>([]);
  readonly statusMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);

  readonly showModal = signal<boolean>(false);
  readonly editingId = signal<string | null>(null);
  readonly formName = signal<string>('');
  readonly formDefault = signal<boolean>(false);
  readonly formVars = signal<KeyValuePair[]>([]);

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
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to load projects'),
    });
  }

  @HostListener('window:keydown.escape')
  onEscape(): void {
    if (this.showModal()) this.showModal.set(false);
  }

  onMobileProjectChange(projectId: string): void {
    if (projectId) this.workspaceService.activeProjectId.set(projectId);
  }

  selectProject(projectId: string, forceRefresh = false): void {
    const seq = ++this.projectLoadSeq;
    this.selectedProjectId.set(projectId);
    if (this.workspaceService.activeProjectId() !== projectId) {
      this.workspaceService.activeProjectId.set(projectId);
    }
    this.currentRole.set(null);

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
    this.workspaceService.getEnvironments(projectId, forceRefresh).subscribe({
      next: (envs) => {
        if (seq === this.projectLoadSeq) this.environments.set(envs);
      },
      error: () => {
        if (seq === this.projectLoadSeq) this.environments.set([]);
      },
    });
  }

  openCreate(): void {
    this.editingId.set(null);
    this.formName.set('');
    this.formDefault.set(false);
    this.formVars.set([{ key: 'baseUrl', value: 'http://localhost:8080', enabled: true }]);
    this.showModal.set(true);
  }

  openEdit(env: EnvironmentDto): void {
    this.editingId.set(env.id);
    this.formName.set(env.name);
    this.formDefault.set(env.isDefault);
    const disabled = new Set(env.disabledVariables || []);
    const rows = Object.entries(env.variables || {}).map(([key, v]) => ({
      key,
      value: v != null ? String(v) : '',
      enabled: !disabled.has(key),
    }));
    this.formVars.set(rows.length > 0 ? rows : [{ key: '', value: '', enabled: true }]);
    this.showModal.set(true);
  }

  save(): void {
    const projectId = this.selectedProjectId();
    const name = this.formName().trim();
    if (!projectId || !name) return;

    const variables: Record<string, string> = {};
    const disabledVariables: string[] = [];
    this.formVars().forEach((r) => {
      const k = r.key.trim();
      if (k) {
        variables[k] = r.value;
        if (!r.enabled) disabledVariables.push(k);
      }
    });

    const id = this.editingId();
    if (id) {
      this.workspaceService
        .updateEnvironment(id, { name, variables, disabledVariables, isDefault: this.formDefault() })
        .subscribe({
          next: () => {
            this.showModal.set(false);
            this.selectProject(projectId, true);
            this.statusMessage.set('Environment updated');
          },
          error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to update environment'),
        });
    } else {
      this.workspaceService
        .createEnvironment({ projectId, name, variables, disabledVariables, isDefault: this.formDefault() })
        .subscribe({
          next: () => {
            this.showModal.set(false);
            this.selectProject(projectId, true);
            this.statusMessage.set('Environment created');
          },
          error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to create environment'),
        });
    }
  }

  isVarDisabled(env: EnvironmentDto, key: string): boolean {
    return (env.disabledVariables || []).includes(key);
  }

  deleteEnv(envId: string): void {
    const projectId = this.selectedProjectId();
    this.workspaceService.deleteEnvironment(envId).subscribe({
      next: () => {
        if (projectId) this.selectProject(projectId, true);
        this.statusMessage.set('Environment deleted');
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to delete environment'),
    });
  }

  addVarRow(): void {
    this.formVars.update((r) => [...r, { key: '', value: '', enabled: true }]);
  }

  removeVarRow(index: number): void {
    this.formVars.update((r) => r.filter((_, i) => i !== index));
  }

  objectEntries(obj?: Record<string, unknown> | null): { key: string; value: string }[] {
    if (!obj) return [];
    return Object.entries(obj).map(([key, v]) => ({ key, value: v != null ? String(v) : '' }));
  }
}
