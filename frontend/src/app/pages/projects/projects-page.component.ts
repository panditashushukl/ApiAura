import { CommonModule } from '@angular/common';
import { Component, HostListener, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';
import {
  ProjectDto,
  ProjectMemberDto,
  ProjectMemberRole,
} from '../../core/models/workspace.models';
import { AdminService } from '../../core/services/admin.service';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';
import { EmptyStateComponent } from '../../shared/ui/empty-state.component';
import { BreadcrumbItem, PageHeaderComponent } from '../../shared/ui/page-header.component';
import { StatusBannerComponent } from '../../shared/ui/status-banner.component';
import {
  ProjectCandidateUser,
  ProjectDetailsPaneComponent,
} from './project-details-pane.component';

@Component({
  selector: 'app-projects-page',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    ProjectDetailsPaneComponent,
    PageHeaderComponent,
    StatusBannerComponent,
    EmptyStateComponent,
  ],
  template: `
    <div class="h-full flex flex-col bg-app overflow-y-auto">
      @if (!selectedProject()) {
        <app-page-header
          title="Projects"
          subtitle="Manage API projects, team access, and Postman / OpenAPI imports."
          icon="▤"
          [breadcrumbs]="breadcrumbs"
        >
          <button
            type="button"
            (click)="openCreate()"
            class="btn-bhagwa px-4 py-2 text-xs rounded-xl shadow-sm cursor-pointer"
          >
            + New Project
          </button>
        </app-page-header>
      }

      <app-status-banner
        [successMessage]="statusMessage()"
        [errorMessage]="errorMessage()"
        (dismiss)="statusMessage.set(null); errorMessage.set(null)"
      ></app-status-banner>

      <div class="p-4 sm:p-6 max-w-6xl w-full mx-auto space-y-6">

      @if (selectedProject(); as detailProject) {
        <app-project-details-pane
          [project]="detailProject"
          [isActive]="workspaceService.activeProjectId() === detailProject.id"
          [currentAccessLabel]="accessBadge(detailProject.id)"
          [members]="members()"
          [candidateUsers]="candidateUsers()"
          [isAdminUser]="authService.isAdmin()"
          [canEdit]="canEdit(detailProject.id)"
          [canAddMembers]="canEdit(detailProject.id)"
          [canManageMembers]="canManageMembers(detailProject.id)"
          [currentUserId]="authService.currentUser()?.id ?? null"
          [isLoadingMembers]="isLoadingMembers()"
          [isLoadingCandidates]="isLoadingCandidates()"
          [isMutatingMember]="isMutatingMember()"
          [environmentCount]="detailEnvCount()"
          [folderCount]="detailFolderCount()"
          [workflowCount]="detailWorkflowCount()"
          (back)="closeDetails()"
          (setActive)="workspaceService.activeProjectId.set($event.id)"
          (openWorkbench)="openWorkbench($event)"
          (editProject)="openEdit($event)"
          (openImportExport)="openImportExport($event)"
          (deleteProject)="deleteProject($event)"
          (addMember)="handleAddMember($event)"
          (changeMemberRole)="handleChangeMemberRole($event)"
          (removeMember)="removeMember($event)"
        ></app-project-details-pane>
      } @else {
        @if (projects().length === 0) {
          <app-empty-state
            icon="▤"
            title="No projects found"
            message="Create your first project to organize environments, folders, API endpoints, test suites, and workflows."
            actionLabel="+ New Project"
            (actionClick)="openCreate()"
          ></app-empty-state>
        } @else {
          <div class="flex flex-col gap-3">
            @for (proj of projects(); track proj.id) {
              <div
                class="bg-surface border rounded-2xl p-4 sm:px-5 sm:py-4 flex flex-col lg:flex-row lg:items-center justify-between gap-4 transition-all"
                [ngClass]="
                  workspaceService.activeProjectId() === proj.id
                    ? 'border-bhagwa-500/50 shadow-sm'
                    : 'border-app hover:border-bhagwa-500/30'
                "
              >
                <div class="flex items-start sm:items-center gap-3.5 min-w-0 flex-1">
                  <div class="w-10 h-10 rounded-xl bg-bhagwa-500/10 border border-bhagwa-500/25 text-bhagwa font-bold text-sm flex items-center justify-center shrink-0">
                    {{ proj.name.charAt(0).toUpperCase() || 'P' }}
                  </div>
                  <div class="min-w-0 flex-1 space-y-1">
                    <div class="flex items-center gap-2 flex-wrap">
                      <button
                        type="button"
                        (click)="openDetails(proj)"
                        class="text-sm font-bold text-main hover:text-bhagwa truncate text-left cursor-pointer transition-colors"
                      >
                        {{ proj.name }}
                      </button>
                      @if (accessBadge(proj.id); as badge) {
                        <span class="text-[10px] font-bold uppercase px-2 py-0.5 rounded-full bg-bhagwa-500/10 text-bhagwa border border-bhagwa-500/25 shrink-0">
                          {{ badge }}
                        </span>
                      }
                    </div>
                    <div class="flex items-center gap-2.5 flex-wrap">
                      <p class="text-xs text-secondary truncate">
                        {{ proj.description || 'No description provided.' }}
                      </p>
                      @if (proj.baseUrl) {
                        <p class="text-[11px] font-mono text-muted truncate bg-subtle px-2 py-0.5 rounded-md border border-subtle max-w-xs">
                          {{ proj.baseUrl }}
                        </p>
                      }
                    </div>
                  </div>
                </div>

                <div class="flex items-center gap-2 flex-wrap lg:flex-nowrap shrink-0 pt-3 lg:pt-0 border-t lg:border-t-0 border-subtle">
                  <button
                    type="button"
                    (click)="workspaceService.activeProjectId.set(proj.id)"
                    class="px-2.5 py-1.5 text-xs font-semibold rounded-lg whitespace-nowrap cursor-pointer transition-colors"
                    [ngClass]="
                      workspaceService.activeProjectId() === proj.id
                        ? 'text-bhagwa bg-bhagwa-500/10 border border-bhagwa-500/25'
                        : 'text-secondary hover:text-main bg-subtle border border-app'
                    "
                  >
                    {{ workspaceService.activeProjectId() === proj.id ? '✓ Active' : 'Set Active' }}
                  </button>
                  <button
                    type="button"
                    (click)="openDetails(proj)"
                    class="px-2.5 py-1.5 text-xs font-semibold bg-bhagwa-500/10 border border-bhagwa-500/25 rounded-lg text-bhagwa hover:bg-bhagwa-500/20 whitespace-nowrap cursor-pointer transition-colors"
                  >
                    Details
                  </button>
                  <button
                    type="button"
                    (click)="openDetails(proj, true)"
                    class="px-2.5 py-1.5 text-xs font-semibold bg-subtle border border-app rounded-lg text-secondary hover:text-main whitespace-nowrap cursor-pointer transition-colors"
                  >
                    Members
                  </button>
                  <button
                    type="button"
                    (click)="openImportExport(proj)"
                    class="px-2.5 py-1.5 text-xs font-semibold bg-subtle border border-app rounded-lg text-secondary hover:text-main whitespace-nowrap cursor-pointer transition-colors"
                  >
                    Import/Export
                  </button>
                  @if (canEdit(proj.id)) {
                    <button
                      type="button"
                      (click)="openEdit(proj)"
                      class="px-2.5 py-1.5 text-xs font-semibold bg-subtle border border-app rounded-lg text-secondary hover:text-main whitespace-nowrap cursor-pointer transition-colors"
                    >
                      Edit
                    </button>
                  }
                  @if (canManageMembers(proj.id)) {
                    <button
                      type="button"
                      (click)="deleteProject(proj.id)"
                      class="px-2.5 py-1.5 text-xs font-semibold bg-rose-500/10 border border-rose-500/20 rounded-lg text-rose-600 dark:text-rose-400 hover:bg-rose-500/20 whitespace-nowrap cursor-pointer transition-colors"
                    >
                      Delete
                    </button>
                  }
                </div>
              </div>
            }
          </div>
        }
      }

      <!-- Create / Edit Project Modal -->
      @if (showModal()) {
        <div
          class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="project-modal-title"
          (click)="showModal.set(false)"
        >
          <div
            class="w-full max-w-md bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-2xl"
            (click)="$event.stopPropagation()"
          >
            <h2 id="project-modal-title" class="text-base font-bold text-main">
              {{ editingId() ? 'Edit Project' : 'Create Project' }}
            </h2>
            <div class="space-y-3">
              <input type="text" [ngModel]="formName()" (ngModelChange)="formName.set($event)" placeholder="Project Name" class="input-aura w-full px-3.5 py-2 text-xs" />
              <input type="text" [ngModel]="formBaseUrl()" (ngModelChange)="formBaseUrl.set($event)" placeholder="Base URL (e.g. http://localhost:8080)" class="input-aura w-full px-3.5 py-2 text-xs font-mono" />
              <textarea [ngModel]="formDesc()" (ngModelChange)="formDesc.set($event)" placeholder="Description" rows="3" class="input-aura w-full px-3.5 py-2 text-xs"></textarea>
            </div>
            <div class="flex justify-end gap-2 pt-2">
              <button type="button" (click)="showModal.set(false)" class="btn-secondary px-4 py-2 text-xs rounded-xl cursor-pointer">Cancel</button>
              <button type="button" [disabled]="!formName().trim()" (click)="save()" class="btn-bhagwa px-4 py-2 text-xs rounded-xl cursor-pointer">
                {{ editingId() ? 'Save Changes' : 'Create' }}
              </button>
            </div>
          </div>
        </div>
      }

      <!-- Import / Export Modal -->
      @if (showImportExportModal() && targetProject()) {
        <div
          class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="import-export-modal-title"
          (click)="showImportExportModal.set(false)"
        >
          <div
            class="w-full max-w-lg bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-2xl"
            (click)="$event.stopPropagation()"
          >
            <div class="flex items-center justify-between">
              <h2 id="import-export-modal-title" class="text-base font-bold text-main">Import / Export — {{ targetProject()!.name }}</h2>
              <button type="button" (click)="showImportExportModal.set(false)" class="btn-secondary w-8 h-8 rounded-lg flex items-center justify-center text-xs cursor-pointer" aria-label="Close import export modal">✕</button>
            </div>

            <div class="flex items-center justify-between p-3 rounded-xl bg-subtle border border-app">
              <span class="text-xs font-semibold text-main">Export as Postman Collection v2.1</span>
              <button type="button" (click)="exportCollection()" class="btn-secondary px-3 py-1.5 text-xs rounded-lg text-bhagwa cursor-pointer">
                Download JSON
              </button>
            </div>

            @if (canEdit(targetProject()!.id)) {
              <div class="border-t border-app pt-4 space-y-3">
                <div class="flex items-center justify-between">
                  <span class="text-xs font-bold text-main">Import Collection</span>
                  <select [ngModel]="importFormat()" (ngModelChange)="importFormat.set($event)" class="input-aura px-2.5 py-1 text-xs">
                    <option value="POSTMAN">Postman v2.1 JSON</option>
                    <option value="OPENAPI">OpenAPI 3.0 JSON</option>
                  </select>
                </div>
                <textarea
                  [ngModel]="importContent()"
                  (ngModelChange)="importContent.set($event)"
                  rows="6"
                  placeholder="Paste Postman Collection or OpenAPI JSON here..."
                  class="input-aura w-full p-3 text-xs font-mono"
                ></textarea>
                <div class="flex justify-end">
                  <button type="button" [disabled]="!importContent().trim()" (click)="runImport()" class="btn-bhagwa px-4 py-2 text-xs rounded-xl cursor-pointer">
                    Import into Project
                  </button>
                </div>
              </div>
            }
          </div>
        </div>
      }
      </div>
    </div>
  `,
})
export class ProjectsPageComponent implements OnInit {
  readonly workspaceService = inject(WorkspaceService);
  readonly authService = inject(AuthService);
  private readonly adminService = inject(AdminService);
  private readonly router = inject(Router);

  readonly projects = signal<ProjectDto[]>([]);
  readonly breadcrumbs: BreadcrumbItem[] = [
    { label: 'Platform', route: '/workspace' },
    { label: 'Design' },
    { label: 'Projects' },
  ];

  @HostListener('window:keydown.escape')
  onEscape(): void {
    if (this.showImportExportModal()) {
      this.showImportExportModal.set(false);
    } else if (this.showModal()) {
      this.showModal.set(false);
    }
  }
  readonly rolesByProject = signal<Record<string, ProjectMemberRole>>({});
  readonly statusMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);

  readonly selectedProjectId = signal<string | null>(null);
  readonly selectedProject = computed(
    () => this.projects().find((p) => p.id === this.selectedProjectId()) ?? null,
  );

  readonly showModal = signal<boolean>(false);
  readonly editingId = signal<string | null>(null);
  readonly formName = signal<string>('');
  readonly formBaseUrl = signal<string>('');
  readonly formDesc = signal<string>('');

  readonly targetProject = signal<ProjectDto | null>(null);
  readonly members = signal<ProjectMemberDto[]>([]);
  readonly candidateUsers = signal<ProjectCandidateUser[]>([]);
  readonly isLoadingMembers = signal<boolean>(false);
  readonly isLoadingCandidates = signal<boolean>(false);
  readonly isMutatingMember = signal<boolean>(false);

  readonly detailEnvCount = signal<number>(0);
  readonly detailFolderCount = signal<number>(0);
  readonly detailWorkflowCount = signal<number>(0);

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
              error: () => {},
            });
          });
        }
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to load projects'),
    });
  }

  accessBadge(projectId: string): string | null {
    const memberRole = this.rolesByProject()[projectId];
    if (memberRole) return memberRole;
    if (this.authService.isSuperAdmin()) return 'SUPER_ADMIN';
    if (this.authService.isAdmin()) return 'ADMIN';
    return null;
  }

  canEdit(projectId: string): boolean {
    const r = this.rolesByProject()[projectId];
    return (
      r === 'OWNER' ||
      r === 'EDITOR' ||
      r === 'MEMBER' ||
      this.authService.isAdmin()
    );
  }

  canManageMembers(projectId: string): boolean {
    return this.rolesByProject()[projectId] === 'OWNER' || this.authService.isAdmin();
  }

  openDetails(proj: ProjectDto, scrollToMembers = false): void {
    this.selectedProjectId.set(proj.id);
    this.targetProject.set(proj);
    this.members.set([]);
    this.candidateUsers.set([]);
    this.detailEnvCount.set(0);
    this.detailFolderCount.set(0);
    this.detailWorkflowCount.set(0);

    this.loadProjectDetailsData(proj);

    if (scrollToMembers) {
      setTimeout(() => {
        document.getElementById('project-members-section')?.scrollIntoView({
          behavior: 'smooth',
          block: 'start',
        });
      }, 60);
    }
  }

  closeDetails(): void {
    this.selectedProjectId.set(null);
    this.members.set([]);
    this.candidateUsers.set([]);
  }

  private loadProjectDetailsData(proj: ProjectDto): void {
    this.isLoadingMembers.set(true);
    this.workspaceService.getProjectMembers(proj.id).subscribe({
      next: (list) => {
        this.members.set(list);
        this.isLoadingMembers.set(false);
        const me = list.find((m) => m.userId === this.authService.currentUser()?.id);
        if (me) {
          this.rolesByProject.update((prev) => ({ ...prev, [proj.id]: me.role }));
        }
      },
      error: (err) => {
        this.isLoadingMembers.set(false);
        this.errorMessage.set(err?.error?.message || 'Failed to load project members');
      },
    });

    this.workspaceService.getEnvironments(proj.id).subscribe({
      next: (list) => this.detailEnvCount.set(list.length),
      error: () => this.detailEnvCount.set(0),
    });
    this.workspaceService.getFolders(proj.id).subscribe({
      next: (list) => this.detailFolderCount.set(list.length),
      error: () => this.detailFolderCount.set(0),
    });
    this.workspaceService.getWorkflowsByProject(proj.id).subscribe({
      next: (list) => this.detailWorkflowCount.set(list.length),
      error: () => this.detailWorkflowCount.set(0),
    });

    if (this.authService.isAdmin()) {
      this.loadCandidateUsers(proj);
    }
  }

  private loadCandidateUsers(proj: ProjectDto): void {
    this.isLoadingCandidates.set(true);

    const orgMembers$ = proj.organizationId
      ? this.adminService.getOrganizationMembers(proj.organizationId).pipe(catchError(() => of([])))
      : of([]);
    const allUsers$ = this.adminService.getUsers().pipe(catchError(() => of([])));

    forkJoin({ orgMembers: orgMembers$, allUsers: allUsers$ }).subscribe({
      next: ({ orgMembers, allUsers }) => {
        const merged = new Map<string, ProjectCandidateUser>();
        for (const member of orgMembers) {
          merged.set(member.userId, {
            userId: member.userId,
            name: member.userName,
            email: member.userEmail,
            source: 'Org',
          });
        }
        for (const user of allUsers) {
          if (!merged.has(user.id)) {
            merged.set(user.id, {
              userId: user.id,
              name: user.name,
              email: user.email,
              source: proj.organizationId ? 'User' : undefined,
            });
          }
        }
        this.candidateUsers.set(Array.from(merged.values()));
        this.isLoadingCandidates.set(false);
      },
      error: () => {
        this.candidateUsers.set([]);
        this.isLoadingCandidates.set(false);
      },
    });
  }

  openWorkbench(proj: ProjectDto): void {
    this.workspaceService.activeProjectId.set(proj.id);
    this.router.navigate(['/workspace']);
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
            this.errorMessage.set(null);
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
            this.errorMessage.set(null);
          },
          error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to create project'),
        });
    }
  }

  deleteProject(projectId: string): void {
    this.workspaceService.deleteProject(projectId).subscribe({
      next: () => {
        this.projects.update((prev) => prev.filter((p) => p.id !== projectId));
        if (this.selectedProjectId() === projectId) {
          this.closeDetails();
        }
        if (this.workspaceService.activeProjectId() === projectId) {
          this.workspaceService.activeProjectId.set(this.projects()[0]?.id ?? null);
        }
        this.statusMessage.set('Project deleted');
        this.errorMessage.set(null);
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to delete project'),
    });
  }

  handleAddMember(payload: { userId?: string; email?: string; role: ProjectMemberRole }): void {
    const proj = this.selectedProject();
    if (!proj) return;

    this.isMutatingMember.set(true);
    this.errorMessage.set(null);
    this.workspaceService.addProjectMember(proj.id, payload).subscribe({
      next: (added) => {
        this.members.update((prev) => [...prev, added]);
        this.isMutatingMember.set(false);
        this.statusMessage.set(`Added ${added.userName} as ${added.role}`);
      },
      error: (err) => {
        this.isMutatingMember.set(false);
        this.errorMessage.set(err?.error?.message || 'Failed to add member');
      },
    });
  }

  handleChangeMemberRole(event: { userId: string; role: ProjectMemberRole }): void {
    const proj = this.selectedProject();
    if (!proj) return;

    this.isMutatingMember.set(true);
    this.errorMessage.set(null);
    this.workspaceService.updateProjectMemberRole(proj.id, event.userId, event.role).subscribe({
      next: (updated) => {
        this.members.update((prev) =>
          prev.map((m) => (m.userId === updated.userId ? updated : m)),
        );
        if (updated.userId === this.authService.currentUser()?.id) {
          this.rolesByProject.update((prev) => ({ ...prev, [proj.id]: updated.role }));
        }
        this.isMutatingMember.set(false);
        this.statusMessage.set(`Updated ${updated.userName}'s role to ${updated.role}`);
      },
      error: (err) => {
        this.isMutatingMember.set(false);
        this.errorMessage.set(err?.error?.message || 'Failed to update member role');
      },
    });
  }

  removeMember(userId: string): void {
    const proj = this.selectedProject();
    if (!proj) return;

    this.isMutatingMember.set(true);
    this.errorMessage.set(null);
    this.workspaceService.removeProjectMember(proj.id, userId).subscribe({
      next: () => {
        this.members.update((prev) => prev.filter((m) => m.userId !== userId));
        this.isMutatingMember.set(false);
        this.statusMessage.set('Member removed');
      },
      error: (err) => {
        this.isMutatingMember.set(false);
        this.errorMessage.set(err?.error?.message || 'Failed to remove member');
      },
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
        if (this.selectedProjectId() === proj.id) {
          this.workspaceService.getFolders(proj.id).subscribe({
            next: (list) => this.detailFolderCount.set(list.length),
            error: () => {},
          });
        }
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Import failed'),
    });
  }
}
