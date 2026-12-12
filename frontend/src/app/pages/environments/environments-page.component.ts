import { CommonModule } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  EnvironmentDto,
  KeyValuePair,
  ProjectDto,
  ProjectMemberRole,
} from '../../core/models/workspace.models';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';

@Component({
  selector: 'app-environments-page',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="p-6 max-w-6xl mx-auto space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 class="text-xl font-bold text-main">Environments</h1>
          <p class="text-xs text-secondary mt-0.5">
            Configure environment variables ({{ '{{baseUrl}}' }}, tokens) per project.
          </p>
        </div>

        <div class="flex items-center gap-3">
          <select
            [ngModel]="selectedProjectId()"
            (ngModelChange)="selectProject($event)"
            class="px-3 py-2 text-xs font-semibold bg-surface border border-app rounded-xl text-main"
          >
            @for (proj of projects(); track proj.id) {
              <option [value]="proj.id">{{ proj.name }}</option>
            }
          </select>
          @if (currentRole()) {
            <span class="text-[10px] font-bold uppercase px-2 py-1 rounded-lg bg-bhagwa-500/10 text-bhagwa border border-bhagwa-500/25">
              {{ currentRole() }}
            </span>
          }
          @if (canEdit()) {
            <button
              type="button"
              (click)="openCreate()"
              class="px-4 py-2 bg-bhagwa-600 hover:bg-bhagwa-700 text-white text-xs font-semibold rounded-xl shadow-sm cursor-pointer"
            >
              + New Environment
            </button>
          }
        </div>
      </div>

      @if (statusMessage() || errorMessage()) {
        <div
          class="px-4 py-2.5 rounded-xl border text-xs font-semibold flex items-center justify-between"
          [ngClass]="
            errorMessage()
              ? 'bg-rose-500/10 border-rose-500/20 text-rose-600 dark:text-rose-400'
              : 'bg-emerald-500/10 border-emerald-500/20 text-emerald-600 dark:text-emerald-400'
          "
        >
          <span>{{ errorMessage() ? '✕ ' + errorMessage() : '✓ ' + statusMessage() }}</span>
          <button type="button" (click)="statusMessage.set(null); errorMessage.set(null)" class="cursor-pointer">
            Dismiss
          </button>
        </div>
      }

      @if (environments().length === 0) {
        <div class="bg-surface border border-app rounded-2xl p-10 text-center text-xs text-muted">
          No environments in this project yet.
        </div>
      } @else {
        <div class="grid grid-cols-1 md:grid-cols-2 gap-4">
          @for (env of environments(); track env.id) {
            <div class="bg-surface border border-app rounded-2xl p-5 space-y-3">
              <div class="flex items-center justify-between">
                <div class="flex items-center gap-2">
                  <h2 class="text-sm font-bold text-main">{{ env.name }}</h2>
                  @if (env.isDefault) {
                    <span class="text-[10px] font-bold px-2 py-0.5 rounded-full bg-bhagwa-500/10 text-bhagwa border border-bhagwa-500/25">
                      Default
                    </span>
                  }
                </div>
                @if (canEdit()) {
                  <div class="flex items-center gap-2">
                    <button type="button" (click)="openEdit(env)" class="px-2.5 py-1 text-xs font-semibold bg-subtle border border-app rounded-lg text-secondary hover:text-main cursor-pointer">
                      Edit
                    </button>
                    <button type="button" (click)="deleteEnv(env.id)" class="px-2.5 py-1 text-xs font-semibold bg-rose-500/10 border border-rose-500/20 rounded-lg text-rose-600 dark:text-rose-400 cursor-pointer">
                      Delete
                    </button>
                  </div>
                }
              </div>

              <div class="bg-subtle border border-subtle rounded-xl p-3 space-y-1">
                @for (entry of objectEntries(env.variables); track entry.key) {
                  <div class="flex items-center justify-between text-xs font-mono">
                    <span class="text-main font-semibold">{{ entry.key }}</span>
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

      @if (showModal() && canEdit()) {
        <div class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div class="w-full max-w-lg bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-xl max-h-[85vh] overflow-y-auto">
            <h2 class="text-base font-bold text-main">{{ editingId() ? 'Edit Environment' : 'New Environment' }}</h2>
            <input
              type="text"
              [ngModel]="formName()"
              (ngModelChange)="formName.set($event)"
              placeholder="Environment Name (e.g. Localhost, Prod)"
              class="w-full px-3 py-2 text-xs bg-subtle border border-app rounded-xl text-main"
            />
            <label class="flex items-center gap-2 text-xs text-secondary cursor-pointer">
              <input type="checkbox" [ngModel]="formDefault()" (ngModelChange)="formDefault.set($event)" />
              Set as default environment
            </label>
            <div class="space-y-2">
              <div class="flex items-center justify-between">
                <span class="text-xs font-semibold text-secondary">Variables</span>
                <button type="button" (click)="addVarRow()" class="text-xs font-semibold text-bhagwa hover:underline cursor-pointer">+ Add Variable</button>
              </div>
              @for (row of formVars(); track $index) {
                <div class="flex items-center gap-2">
                  <input type="text" [(ngModel)]="row.key" placeholder="Key" class="flex-1 px-2.5 py-1.5 text-xs bg-subtle border border-app rounded-lg text-main" />
                  <input type="text" [(ngModel)]="row.value" placeholder="Value" class="flex-1 px-2.5 py-1.5 text-xs bg-subtle border border-app rounded-lg text-main" />
                  <button type="button" (click)="removeVarRow($index)" class="text-xs text-rose-600 dark:text-rose-400 px-2 cursor-pointer">✕</button>
                </div>
              }
            </div>
            <div class="flex justify-end gap-2 pt-2">
              <button type="button" (click)="showModal.set(false)" class="px-4 py-2 text-xs font-medium bg-surface border border-app rounded-xl text-secondary cursor-pointer">Cancel</button>
              <button type="button" (click)="save()" class="px-4 py-2 text-xs font-semibold bg-bhagwa-600 hover:bg-bhagwa-700 text-white rounded-xl cursor-pointer">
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

  readonly canEdit = computed(() => {
    const r = this.currentRole();
    return r === 'OWNER' || r === 'EDITOR' || r === 'MEMBER' || this.authService.isSuperAdmin();
  });

  ngOnInit(): void {
    this.workspaceService.getMyProjects().subscribe({
      next: (list) => {
        this.projects.set(list);
        const preferred = this.workspaceService.activeProjectId();
        const target = list.find((p) => p.id === preferred)?.id ?? list[0]?.id ?? null;
        if (target) this.selectProject(target);
      },
    });
  }

  selectProject(projectId: string): void {
    this.selectedProjectId.set(projectId);
    this.workspaceService.activeProjectId.set(projectId);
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
      next: (envs) => this.environments.set(envs),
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
    const rows = Object.entries(env.variables || {}).map(([key, v]) => ({
      key,
      value: v != null ? String(v) : '',
      enabled: true,
    }));
    this.formVars.set(rows.length > 0 ? rows : [{ key: '', value: '', enabled: true }]);
    this.showModal.set(true);
  }

  save(): void {
    const projectId = this.selectedProjectId();
    const name = this.formName().trim();
    if (!projectId || !name) return;

    const variables: Record<string, string> = {};
    this.formVars().forEach((r) => {
      if (r.key.trim()) variables[r.key.trim()] = r.value;
    });

    const id = this.editingId();
    if (id) {
      this.workspaceService
        .updateEnvironment(id, { name, variables, isDefault: this.formDefault() })
        .subscribe({
          next: () => {
            this.showModal.set(false);
            this.selectProject(projectId);
            this.statusMessage.set('Environment updated');
          },
          error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to update environment'),
        });
    } else {
      this.workspaceService
        .createEnvironment({ projectId, name, variables, isDefault: this.formDefault() })
        .subscribe({
          next: () => {
            this.showModal.set(false);
            this.selectProject(projectId);
            this.statusMessage.set('Environment created');
          },
          error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to create environment'),
        });
    }
  }

  deleteEnv(envId: string): void {
    const projectId = this.selectedProjectId();
    this.workspaceService.deleteEnvironment(envId).subscribe({
      next: () => {
        if (projectId) this.selectProject(projectId);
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
