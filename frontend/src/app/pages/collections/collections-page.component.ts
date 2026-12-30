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
import { forkJoin } from 'rxjs';
import {
  ApiEndpointDto,
  FolderDto,
  HttpMethod,
  ProjectDto,
  ProjectMemberRole,
} from '../../core/models/workspace.models';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';
import { EmptyStateComponent } from '../../shared/ui/empty-state.component';
import { methodBadgeClass } from '../../shared/ui/http-badges.util';
import { BreadcrumbItem, PageHeaderComponent } from '../../shared/ui/page-header.component';
import { StatusBannerComponent } from '../../shared/ui/status-banner.component';

@Component({
  selector: 'app-collections-page',
  standalone: true,
  imports: [CommonModule, FormsModule, PageHeaderComponent, StatusBannerComponent, EmptyStateComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="h-full flex flex-col bg-app overflow-y-auto">
      <app-page-header
        title="Folders & APIs"
        subtitle="Organize folders and reusable HTTP endpoints for the active project."
        icon="⬡"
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
            (click)="openCreateFolder()"
            class="btn-bhagwa px-4 py-2 text-xs rounded-xl shadow-sm cursor-pointer"
          >
            + New Folder
          </button>
        }
      </app-page-header>

      <app-status-banner
        [successMessage]="statusMessage()"
        [errorMessage]="errorMessage()"
        (dismiss)="statusMessage.set(null); errorMessage.set(null)"
      ></app-status-banner>

      <div class="p-4 sm:p-6 max-w-6xl w-full mx-auto space-y-5">
        @if (isLoading()) {
          <div class="bg-surface border border-app rounded-2xl p-8 text-center text-xs text-muted">
            Loading folders &amp; APIs...
          </div>
        } @else if (folders().length === 0) {
          <app-empty-state
            icon="⬡"
            title="No folders in this project yet"
            message="Group your HTTP endpoints into folders so you can reuse them across the Workbench, Test Suites, and Workflows."
            [actionLabel]="canEdit() ? '+ New Folder' : ''"
            (actionClick)="openCreateFolder()"
          ></app-empty-state>
        } @else {
          <div class="space-y-4">
            @for (folder of folders(); track folder.id) {
              <div class="bg-surface border border-app rounded-2xl overflow-hidden">
                <div class="px-4 sm:px-5 py-3.5 bg-subtle border-b border-app flex flex-wrap items-center justify-between gap-3">
                  <div class="min-w-0">
                    <div class="flex items-center gap-2">
                      <h2 class="text-sm font-bold text-main truncate">{{ folder.name }}</h2>
                      <span class="text-[10px] font-mono px-1.5 py-0.5 rounded-full bg-surface border border-app text-muted leading-none">
                        {{ (apisByFolder()[folder.id] || []).length }}
                      </span>
                    </div>
                    @if (folder.description) {
                      <p class="text-xs text-muted mt-0.5">{{ folder.description }}</p>
                    }
                  </div>
                  @if (canEdit()) {
                    <div class="flex flex-wrap items-center gap-2 shrink-0">
                      <button
                        type="button"
                        (click)="openCreateApi(folder.id)"
                        class="btn-bhagwa px-3 py-1.5 text-xs rounded-lg cursor-pointer"
                      >
                        + Add API
                      </button>
                      <button
                        type="button"
                        (click)="openEditFolder(folder)"
                        class="btn-secondary px-2.5 py-1.5 text-xs rounded-lg cursor-pointer"
                      >
                        Rename
                      </button>
                      <button
                        type="button"
                        (click)="deleteFolder(folder.id)"
                        class="px-2.5 py-1.5 text-xs font-semibold bg-rose-500/10 hover:bg-rose-500/20 border border-rose-500/25 rounded-lg text-rose-600 dark:text-rose-400 cursor-pointer"
                      >
                        Delete
                      </button>
                    </div>
                  }
                </div>

                <div class="divide-y divide-subtle">
                  @for (api of (apisByFolder()[folder.id] || []); track api.id) {
                    <div class="px-4 sm:px-5 py-3 flex flex-wrap items-center justify-between gap-3 hover:bg-surface-hover transition-colors">
                      <div class="flex items-center gap-3 min-w-0 flex-1">
                        <span
                          class="text-[10px] font-bold px-2 py-0.5 rounded border shrink-0"
                          [ngClass]="methodClass(api.method)"
                        >
                          {{ api.method }}
                        </span>
                        <div class="min-w-0 flex-1">
                          <p class="text-xs font-bold text-main truncate">{{ api.name }}</p>
                          <p class="text-[11px] font-mono text-muted truncate">{{ api.url }}</p>
                        </div>
                      </div>
                      @if (canEdit()) {
                        <div class="flex items-center gap-2 shrink-0">
                          <button
                            type="button"
                            (click)="openEditApi(api)"
                            class="btn-secondary px-2.5 py-1 text-xs rounded-lg cursor-pointer"
                          >
                            Edit
                          </button>
                          <button
                            type="button"
                            (click)="deleteApi(api)"
                            class="px-2.5 py-1 text-xs font-semibold bg-rose-500/10 hover:bg-rose-500/20 border border-rose-500/25 rounded-lg text-rose-600 dark:text-rose-400 cursor-pointer"
                          >
                            Delete
                          </button>
                        </div>
                      }
                    </div>
                  } @empty {
                    <p class="px-5 py-4 text-xs text-muted">No APIs in this folder yet.</p>
                  }
                </div>
              </div>
            }
          </div>
        }
      </div>

      @if (showFolderModal() && canEdit()) {
        <div
          class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="folder-modal-title"
          (click)="showFolderModal.set(false)"
        >
          <div
            class="w-full max-w-md bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-2xl"
            (click)="$event.stopPropagation()"
          >
            <h2 id="folder-modal-title" class="text-base font-bold text-main">
              {{ editingFolderId() ? 'Rename Folder' : 'Create Folder' }}
            </h2>
            <input
              type="text"
              [ngModel]="folderFormName()"
              (ngModelChange)="folderFormName.set($event)"
              (keydown.enter)="saveFolder()"
              placeholder="Folder Name"
              class="input-aura w-full px-3.5 py-2 text-xs"
            />
            <div class="flex justify-end gap-2">
              <button
                type="button"
                (click)="showFolderModal.set(false)"
                class="btn-secondary px-4 py-2 text-xs rounded-xl cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                [disabled]="!folderFormName().trim()"
                (click)="saveFolder()"
                class="btn-bhagwa px-4 py-2 text-xs rounded-xl cursor-pointer"
              >
                Save
              </button>
            </div>
          </div>
        </div>
      }

      @if (showApiModal() && canEdit()) {
        <div
          class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
          role="dialog"
          aria-modal="true"
          aria-labelledby="api-modal-title"
          (click)="showApiModal.set(false)"
        >
          <div
            class="w-full max-w-md bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-2xl"
            (click)="$event.stopPropagation()"
          >
            <h2 id="api-modal-title" class="text-base font-bold text-main">
              {{ editingApiId() ? 'Edit API' : 'Create API' }}
            </h2>
            <div class="space-y-3">
              <input
                type="text"
                [ngModel]="apiFormName()"
                (ngModelChange)="apiFormName.set($event)"
                placeholder="API Name"
                class="input-aura w-full px-3.5 py-2 text-xs"
              />
              <div class="flex gap-2">
                <select
                  [ngModel]="apiFormMethod()"
                  (ngModelChange)="apiFormMethod.set($event)"
                  class="input-aura px-3 py-2 text-xs font-bold"
                >
                  @for (m of httpMethods; track m) {
                    <option [value]="m">{{ m }}</option>
                  }
                </select>
                <input
                  type="text"
                  [ngModel]="apiFormUrl()"
                  (ngModelChange)="apiFormUrl.set($event)"
                  placeholder="http://localhost:8080/..."
                  class="input-aura flex-1 px-3.5 py-2 text-xs font-mono"
                />
              </div>
            </div>
            <div class="flex justify-end gap-2">
              <button
                type="button"
                (click)="showApiModal.set(false)"
                class="btn-secondary px-4 py-2 text-xs rounded-xl cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="button"
                [disabled]="!apiFormName().trim() || !apiFormUrl().trim()"
                (click)="saveApi()"
                class="btn-bhagwa px-4 py-2 text-xs rounded-xl cursor-pointer"
              >
                Save
              </button>
            </div>
          </div>
        </div>
      }
    </div>
  `,
})
export class CollectionsPageComponent implements OnInit {
  private readonly workspaceService = inject(WorkspaceService);
  private readonly authService = inject(AuthService);

  private projectLoadSeq = 0;

  readonly breadcrumbs: BreadcrumbItem[] = [
    { label: 'Platform', route: '/workspace' },
    { label: 'Design' },
    { label: 'Folders & APIs' },
  ];

  readonly httpMethods: HttpMethod[] = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD', 'OPTIONS'];
  readonly methodClass = methodBadgeClass;

  readonly projects = signal<ProjectDto[]>([]);
  readonly selectedProjectId = signal<string | null>(null);
  readonly currentRole = signal<ProjectMemberRole | null>(null);
  readonly folders = signal<FolderDto[]>([]);
  readonly apisByFolder = signal<Record<string, ApiEndpointDto[]>>({});
  readonly isLoading = signal<boolean>(false);
  readonly statusMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);

  readonly showFolderModal = signal<boolean>(false);
  readonly editingFolderId = signal<string | null>(null);
  readonly folderFormName = signal<string>('');

  readonly showApiModal = signal<boolean>(false);
  readonly editingApiId = signal<string | null>(null);
  readonly apiTargetFolderId = signal<string | null>(null);
  readonly apiFormName = signal<string>('');
  readonly apiFormMethod = signal<HttpMethod>('GET');
  readonly apiFormUrl = signal<string>('http://localhost:8080');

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
    if (this.showApiModal()) {
      this.showApiModal.set(false);
    } else if (this.showFolderModal()) {
      this.showFolderModal.set(false);
    }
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
    this.isLoading.set(true);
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

    // Parallel single-project fetches (zero N+1 folder loop).
    forkJoin({
      folders: this.workspaceService.getFolders(projectId, forceRefresh),
      apis: this.workspaceService.getApisByProject(projectId, forceRefresh),
    }).subscribe({
      next: ({ folders, apis }) => {
        if (seq !== this.projectLoadSeq) return;
        const grouped: Record<string, ApiEndpointDto[]> = {};
        for (const api of apis) {
          (grouped[api.folderId] ??= []).push(api);
        }
        this.folders.set(folders);
        this.apisByFolder.set(grouped);
        this.isLoading.set(false);
      },
      error: (err) => {
        if (seq !== this.projectLoadSeq) return;
        this.folders.set([]);
        this.apisByFolder.set({});
        this.isLoading.set(false);
        this.errorMessage.set(err?.error?.message || 'Failed to load folders and APIs');
      },
    });
  }

  private reloadProjectApis(projectId: string): void {
    this.workspaceService.getApisByProject(projectId, true).subscribe({
      next: (apis) => {
        const grouped: Record<string, ApiEndpointDto[]> = {};
        for (const api of apis) {
          (grouped[api.folderId] ??= []).push(api);
        }
        this.apisByFolder.set(grouped);
      },
    });
  }

  openCreateFolder(): void {
    this.editingFolderId.set(null);
    this.folderFormName.set('');
    this.showFolderModal.set(true);
  }

  openEditFolder(folder: FolderDto): void {
    this.editingFolderId.set(folder.id);
    this.folderFormName.set(folder.name);
    this.showFolderModal.set(true);
  }

  saveFolder(): void {
    const projectId = this.selectedProjectId();
    const name = this.folderFormName().trim();
    if (!projectId || !name) return;

    const id = this.editingFolderId();
    if (id) {
      this.workspaceService.updateFolder(id, { name }).subscribe({
        next: () => {
          this.showFolderModal.set(false);
          this.selectProject(projectId, true);
          this.statusMessage.set('Folder updated');
        },
        error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to update folder'),
      });
    } else {
      this.workspaceService.createFolder({ projectId, name }).subscribe({
        next: () => {
          this.showFolderModal.set(false);
          this.selectProject(projectId, true);
          this.statusMessage.set('Folder created');
        },
        error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to create folder'),
      });
    }
  }

  deleteFolder(folderId: string): void {
    const projectId = this.selectedProjectId();
    this.workspaceService.deleteFolder(folderId).subscribe({
      next: () => {
        if (projectId) this.selectProject(projectId, true);
        this.statusMessage.set('Folder deleted');
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to delete folder'),
    });
  }

  openCreateApi(folderId: string): void {
    this.editingApiId.set(null);
    this.apiTargetFolderId.set(folderId);
    this.apiFormName.set('');
    this.apiFormMethod.set('GET');
    this.apiFormUrl.set('http://localhost:8080');
    this.showApiModal.set(true);
  }

  openEditApi(api: ApiEndpointDto): void {
    this.editingApiId.set(api.id);
    this.apiTargetFolderId.set(api.folderId);
    this.apiFormName.set(api.name);
    this.apiFormMethod.set(api.method);
    this.apiFormUrl.set(api.url);
    this.showApiModal.set(true);
  }

  saveApi(): void {
    const projectId = this.selectedProjectId();
    const folderId = this.apiTargetFolderId();
    const name = this.apiFormName().trim();
    const url = this.apiFormUrl().trim();
    if (!projectId || !folderId || !name || !url) return;

    const id = this.editingApiId();
    if (id) {
      this.workspaceService
        .updateApi(id, { name, method: this.apiFormMethod(), url })
        .subscribe({
          next: () => {
            this.showApiModal.set(false);
            this.reloadProjectApis(projectId);
            this.statusMessage.set('API updated');
          },
          error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to update API'),
        });
    } else {
      this.workspaceService
        .createApi({ folderId, name, method: this.apiFormMethod(), url })
        .subscribe({
          next: () => {
            this.showApiModal.set(false);
            this.reloadProjectApis(projectId);
            this.statusMessage.set('API created');
          },
          error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to create API'),
        });
    }
  }

  deleteApi(api: ApiEndpointDto): void {
    const projectId = this.selectedProjectId();
    this.workspaceService.deleteApi(api.id).subscribe({
      next: () => {
        if (projectId) this.reloadProjectApis(projectId);
        this.statusMessage.set('API deleted');
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to delete API'),
    });
  }
}
