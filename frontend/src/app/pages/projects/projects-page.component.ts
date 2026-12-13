import { CommonModule } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ProjectDto,
  ProjectMemberDto,
  ProjectMemberRole,
} from '../../core/models/workspace.models';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';

@Component({
  selector: 'app-projects-page',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="p-6 max-w-6xl mx-auto space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 class="text-xl font-bold text-main">Projects</h1>
          <p class="text-xs text-secondary mt-0.5">
            Manage API workspace projects, team members, and Postman / OpenAPI imports.
          </p>
        </div>
        <button
          type="button"
          (click)="openCreate()"
          class="px-4 py-2 bg-bhagwa-600 hover:bg-bhagwa-700 text-white text-xs font-semibold rounded-xl shadow-sm transition-all cursor-pointer"
        >
          + New Project
        </button>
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

      @if (projects().length === 0) {
        <div class="bg-surface border border-app rounded-2xl p-10 text-center text-xs text-muted">
          No projects found. Click <strong class="text-main">+ New Project</strong> to create one.
        </div>
      } @else {
        <div class="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
          @for (proj of projects(); track proj.id) {
            <div
              class="bg-surface border rounded-2xl p-5 flex flex-col justify-between gap-4 transition-all"
              [ngClass]="
                workspaceService.activeProjectId() === proj.id
                  ? 'border-bhagwa-500/50 shadow-sm'
                  : 'border-app hover:border-bhagwa-500/30'
              "
            >
              <div class="space-y-2">
                <div class="flex items-start justify-between gap-2">
                  <h2 class="text-sm font-bold text-main truncate">{{ proj.name }}</h2>
                  @if (rolesByProject()[proj.id]) {
                    <span class="text-[10px] font-bold uppercase px-2 py-0.5 rounded-full bg-bhagwa-500/10 text-bhagwa border border-bhagwa-500/25 shrink-0">
                      {{ rolesByProject()[proj.id] }}
                    </span>
                  }
                </div>
                <p class="text-xs text-secondary line-clamp-2">
                  {{ proj.description || 'No description provided.' }}
                </p>
                @if (proj.baseUrl) {
                  <p class="text-[11px] font-mono text-muted truncate bg-subtle px-2 py-1 rounded-lg border border-subtle">
                    {{ proj.baseUrl }}
                  </p>
                }
              </div>

              <div class="space-y-2 pt-2 border-t border-subtle">
                <div class="flex items-center justify-between">
                  <button
                    type="button"
                    (click)="workspaceService.activeProjectId.set(proj.id)"
                    class="text-xs font-semibold cursor-pointer"
                    [ngClass]="workspaceService.activeProjectId() === proj.id ? 'text-bhagwa' : 'text-secondary hover:text-main'"
                  >
                    {{ workspaceService.activeProjectId() === proj.id ? '✓ Active' : 'Set Active' }}
                  </button>
                  <div class="flex items-center gap-1.5">
                    <button
                      type="button"
                      (click)="openMembers(proj)"
                      class="px-2 py-1 text-[11px] font-semibold bg-subtle border border-app rounded-lg text-secondary hover:text-main cursor-pointer"
                    >
                      Members
                    </button>
                    <button
                      type="button"
                      (click)="openImportExport(proj)"
                      class="px-2 py-1 text-[11px] font-semibold bg-subtle border border-app rounded-lg text-secondary hover:text-main cursor-pointer"
                    >
                      Import/Export
                    </button>
                  </div>
                </div>

                @if (canEdit(proj.id) || isOwner(proj.id)) {
                  <div class="flex items-center justify-end gap-2">
                    @if (canEdit(proj.id)) {
                      <button
                        type="button"
                        (click)="openEdit(proj)"
                        class="px-2.5 py-1 text-xs font-semibold bg-subtle border border-app rounded-lg text-secondary hover:text-main cursor-pointer"
                      >
                        Edit
                      </button>
                    }
                    @if (isOwner(proj.id)) {
                      <button
                        type="button"
                        (click)="deleteProject(proj.id)"
                        class="px-2.5 py-1 text-xs font-semibold bg-rose-500/10 border border-rose-500/20 rounded-lg text-rose-600 dark:text-rose-400 cursor-pointer"
                      >
                        Delete
                      </button>
                    }
                  </div>
                }
              </div>
            </div>
          }
        </div>
      }

      <!-- Create / Edit Project Modal -->
      @if (showModal()) {
        <div class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div class="w-full max-w-md bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-xl">
            <h2 class="text-base font-bold text-main">{{ editingId() ? 'Edit Project' : 'Create Project' }}</h2>
            <div class="space-y-3">
              <input type="text" [ngModel]="formName()" (ngModelChange)="formName.set($event)" placeholder="Project Name" class="w-full px-3 py-2 text-xs bg-subtle border border-app rounded-xl text-main" />
              <input type="text" [ngModel]="formBaseUrl()" (ngModelChange)="formBaseUrl.set($event)" placeholder="Base URL (e.g. http://localhost:8080)" class="w-full px-3 py-2 text-xs bg-subtle border border-app rounded-xl text-main" />
              <textarea [ngModel]="formDesc()" (ngModelChange)="formDesc.set($event)" placeholder="Description" rows="3" class="w-full px-3 py-2 text-xs bg-subtle border border-app rounded-xl text-main"></textarea>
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

      <!-- Project Members Modal -->
      @if (showMembersModal() && targetProject()) {
        <div class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div class="w-full max-w-lg bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-xl max-h-[85vh] overflow-y-auto">
            <div class="flex items-center justify-between">
              <h2 class="text-base font-bold text-main">Members — {{ targetProject()!.name }}</h2>
              <button type="button" (click)="showMembersModal.set(false)" class="text-xs text-muted hover:text-main cursor-pointer">✕</button>
            </div>

            @if (canEdit(targetProject()!.id)) {
              <div class="flex items-center gap-2">
                <input type="email" [ngModel]="inviteEmail()" (ngModelChange)="inviteEmail.set($event)" placeholder="User email to add..." class="flex-1 px-3 py-2 text-xs bg-subtle border border-app rounded-xl text-main" />
                <select [ngModel]="inviteRole()" (ngModelChange)="inviteRole.set($event)" class="px-2.5 py-2 text-xs bg-subtle border border-app rounded-xl text-main">
                  <option value="EDITOR">EDITOR</option>
                  <option value="MEMBER">MEMBER</option>
                  <option value="VIEWER">VIEWER</option>
                </select>
                <button type="button" (click)="addMember()" class="px-3.5 py-2 text-xs font-semibold bg-bhagwa-600 hover:bg-bhagwa-700 text-white rounded-xl cursor-pointer">Add</button>
              </div>
            }

            <div class="space-y-2">
              @for (m of members(); track m.id) {
                <div class="flex items-center justify-between p-2.5 rounded-xl bg-subtle border border-app text-xs">
                  <div>
                    <p class="font-bold text-main">{{ m.userName }}</p>
                    <p class="text-[11px] text-muted">{{ m.userEmail }}</p>
                  </div>
                  <div class="flex items-center gap-2">
                    <span class="text-[10px] font-bold px-2 py-0.5 rounded bg-bhagwa-500/10 text-bhagwa border border-bhagwa-500/25">{{ m.role }}</span>
                    @if (isOwner(targetProject()!.id) && m.role !== 'OWNER') {
                      <button type="button" (click)="removeMember(m.userId)" class="text-rose-600 dark:text-rose-400 cursor-pointer">Remove</button>
                    }
                  </div>
                </div>
              }
            </div>
          </div>
        </div>
      }

      <!-- Import / Export Modal -->
      @if (showImportExportModal() && targetProject()) {
        <div class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div class="w-full max-w-lg bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-xl">
            <div class="flex items-center justify-between">
              <h2 class="text-base font-bold text-main">Import / Export — {{ targetProject()!.name }}</h2>
              <button type="button" (click)="showImportExportModal.set(false)" class="text-xs text-muted hover:text-main cursor-pointer">✕</button>
            </div>

            <div class="flex items-center justify-between p-3 rounded-xl bg-subtle border border-app">
              <span class="text-xs font-semibold text-main">Export as Postman Collection v2.1</span>
              <button type="button" (click)="exportCollection()" class="px-3 py-1.5 text-xs font-semibold bg-surface border border-app rounded-lg text-bhagwa hover:bg-surface-hover cursor-pointer">
                Download JSON
              </button>
            </div>

            @if (canEdit(targetProject()!.id)) {
              <div class="border-t border-app pt-4 space-y-3">
                <div class="flex items-center justify-between">
                  <span class="text-xs font-bold text-main">Import Collection</span>
                  <select [ngModel]="importFormat()" (ngModelChange)="importFormat.set($event)" class="px-2.5 py-1 text-xs bg-subtle border border-app rounded-lg text-main">
                    <option value="POSTMAN">Postman v2.1 JSON</option>
                    <option value="OPENAPI">OpenAPI 3.0 JSON</option>
                  </select>
                </div>
                <textarea
                  [ngModel]="importContent()"
                  (ngModelChange)="importContent.set($event)"
                  rows="6"
                  placeholder="Paste Postman Collection or OpenAPI JSON here..."
                  class="w-full p-3 text-xs font-mono bg-subtle border border-app rounded-xl text-main"
                ></textarea>
                <div class="flex justify-end">
                  <button type="button" (click)="runImport()" class="px-4 py-2 text-xs font-semibold bg-bhagwa-600 hover:bg-bhagwa-700 text-white rounded-xl cursor-pointer">
                    Import into Project
                  </button>
                </div>
              </div>
            }
          </div>
        </div>
      }
    </div>
  `,
})
export class ProjectsPageComponent implements OnInit {
  readonly workspaceService = inject(WorkspaceService);
  private readonly authService = inject(AuthService);

  readonly projects = signal<ProjectDto[]>([]);
  readonly rolesByProject = signal<Record<string, ProjectMemberRole>>({});
  readonly statusMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);

  readonly showModal = signal<boolean>(false);
  readonly editingId = signal<string | null>(null);
  readonly formName = signal<string>('');
  readonly formBaseUrl = signal<string>('');
  readonly formDesc = signal<string>('');

  readonly targetProject = signal<ProjectDto | null>(null);
  readonly showMembersModal = signal<boolean>(false);
  readonly members = signal<ProjectMemberDto[]>([]);
  readonly inviteEmail = signal<string>('');
  readonly inviteRole = signal<ProjectMemberRole>('EDITOR');

  readonly showImportExportModal = signal<boolean>(false);
  readonly importFormat = signal<'POSTMAN' | 'OPENAPI'>('POSTMAN');
  readonly importContent = signal<string>('');

  ngOnInit(): void {
    this.loadProjects();
  }

  loadProjects(): void {
    this.workspaceService.getMyProjects().subscribe({
      next: (list) => {
        this.projects.set(list);
        if (list.length > 0 && !this.workspaceService.activeProjectId()) {
          this.workspaceService.activeProjectId.set(list[0].id);
        }
        const userId = this.authService.currentUser()?.id;
        if (userId) {
          list.forEach((p) => {
            this.workspaceService.getProjectMembers(p.id).subscribe({
              next: (members) => {
                const me = members.find((m) => m.userId === userId);
                if (me) {
                  this.rolesByProject.update((prev) => ({ ...prev, [p.id]: me.role }));
                }
              },
            });
          });
        }
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to load projects'),
    });
  }

  canEdit(projectId: string): boolean {
    const r = this.rolesByProject()[projectId];
    return r === 'OWNER' || r === 'EDITOR' || r === 'MEMBER' || this.authService.isSuperAdmin();
  }

  isOwner(projectId: string): boolean {
    return this.rolesByProject()[projectId] === 'OWNER' || this.authService.isSuperAdmin();
  }

  openCreate(): void {
    this.editingId.set(null);
    this.formName.set('');
    this.formBaseUrl.set('');
    this.formDesc.set('');
    this.showModal.set(true);
  }

  openEdit(proj: ProjectDto): void {
    this.editingId.set(proj.id);
    this.formName.set(proj.name);
    this.formBaseUrl.set(proj.baseUrl ?? '');
    this.formDesc.set(proj.description ?? '');
    this.showModal.set(true);
  }

  save(): void {
    const name = this.formName().trim();
    if (!name) return;
    const id = this.editingId();
    if (id) {
      this.workspaceService
        .updateProject(id, {
          name,
          baseUrl: this.formBaseUrl().trim() || undefined,
          description: this.formDesc().trim() || undefined,
        })
        .subscribe({
          next: (updated) => {
            this.showModal.set(false);
            this.projects.update((prev) => prev.map((p) => (p.id === updated.id ? updated : p)));
            this.statusMessage.set('Project updated');
          },
          error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to update project'),
        });
    } else {
      this.workspaceService
        .createProject({
          name,
          baseUrl: this.formBaseUrl().trim() || undefined,
          description: this.formDesc().trim() || undefined,
        })
        .subscribe({
          next: (created) => {
            this.showModal.set(false);
            this.projects.update((prev) => [...prev, created]);
            this.rolesByProject.update((prev) => ({ ...prev, [created.id]: 'OWNER' }));
            this.workspaceService.activeProjectId.set(created.id);
            this.statusMessage.set('Project created');
          },
          error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to create project'),
        });
    }
  }

  deleteProject(projectId: string): void {
    this.workspaceService.deleteProject(projectId).subscribe({
      next: () => {
        this.projects.update((prev) => prev.filter((p) => p.id !== projectId));
        if (this.workspaceService.activeProjectId() === projectId) {
          this.workspaceService.activeProjectId.set(this.projects()[0]?.id ?? null);
        }
        this.statusMessage.set('Project deleted');
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to delete project'),
    });
  }

  openMembers(proj: ProjectDto): void {
    this.targetProject.set(proj);
    this.inviteEmail.set('');
    this.showMembersModal.set(true);
    this.workspaceService.getProjectMembers(proj.id).subscribe({
      next: (list) => this.members.set(list),
    });
  }

  addMember(): void {
    const proj = this.targetProject();
    const email = this.inviteEmail().trim();
    if (!proj || !email) return;

    this.workspaceService
      .addProjectMember(proj.id, { email, role: this.inviteRole() })
      .subscribe({
        next: (added) => {
          this.inviteEmail.set('');
          this.members.update((prev) => [...prev, added]);
          this.statusMessage.set('Member added');
        },
        error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to add member'),
      });
  }

  removeMember(userId: string): void {
    const proj = this.targetProject();
    if (!proj) return;
    this.workspaceService.removeProjectMember(proj.id, userId).subscribe({
      next: () => {
        this.members.update((prev) => prev.filter((m) => m.userId !== userId));
        this.statusMessage.set('Member removed');
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to remove member'),
    });
  }

  openImportExport(proj: ProjectDto): void {
    this.targetProject.set(proj);
    this.importContent.set('');
    this.showImportExportModal.set(true);
  }

  exportCollection(): void {
    const proj = this.targetProject();
    if (!proj) return;
    this.workspaceService.exportCollection(proj.id).subscribe({
      next: (data) => {
        const blob = new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `${proj.name.toLowerCase().replace(/\s+/g, '-')}-postman.json`;
        a.click();
        URL.revokeObjectURL(url);
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to export collection'),
    });
  }

  runImport(): void {
    const proj = this.targetProject();
    const content = this.importContent().trim();
    if (!proj || !content) return;

    this.workspaceService.importCollection(proj.id, this.importFormat(), content).subscribe({
      next: (res) => {
        this.showImportExportModal.set(false);
        this.statusMessage.set(`Imported ${res.foldersCreated} folder(s) and ${res.apisCreated} API(s)`);
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Import failed'),
    });
  }
}
