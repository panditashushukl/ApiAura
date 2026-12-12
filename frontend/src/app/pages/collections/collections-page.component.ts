import { CommonModule } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ApiEndpointDto,
  FolderDto,
  HttpMethod,
  ProjectDto,
  ProjectMemberRole,
} from '../../core/models/workspace.models';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';

@Component({
  selector: 'app-collections-page',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="p-6 max-w-6xl mx-auto space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 class="text-xl font-bold text-main">Folders &amp; APIs</h1>
          <p class="text-xs text-secondary mt-0.5">
            Organize folders and HTTP API endpoints for the selected project.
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
              (click)="openCreateFolder()"
              class="px-4 py-2 bg-bhagwa-600 hover:bg-bhagwa-700 text-white text-xs font-semibold rounded-xl shadow-sm cursor-pointer"
            >
              + New Folder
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

      @if (folders().length === 0) {
        <div class="bg-surface border border-app rounded-2xl p-10 text-center text-xs text-muted">
          No folders in this project yet.
        </div>
      } @else {
        <div class="space-y-4">
          @for (folder of folders(); track folder.id) {
            <div class="bg-surface border border-app rounded-2xl overflow-hidden">
              <div class="px-5 py-3.5 bg-subtle border-b border-app flex items-center justify-between">
                <div>
                  <h2 class="text-sm font-bold text-main">{{ folder.name }}</h2>
                  @if (folder.description) {
                    <p class="text-xs text-muted">{{ folder.description }}</p>
                  }
                </div>
                @if (canEdit()) {
                  <div class="flex items-center gap-2">
                    <button type="button" (click)="openCreateApi(folder.id)" class="px-3 py-1.5 text-xs font-semibold bg-bhagwa-600 hover:bg-bhagwa-700 text-white rounded-lg cursor-pointer">
                      + Add API
                    </button>
                    <button type="button" (click)="openEditFolder(folder)" class="px-2.5 py-1.5 text-xs font-semibold bg-surface border border-app rounded-lg text-secondary hover:text-main cursor-pointer">
                      Rename
                    </button>
                    <button type="button" (click)="deleteFolder(folder.id)" class="px-2.5 py-1.5 text-xs font-semibold bg-rose-500/10 border border-rose-500/20 rounded-lg text-rose-600 dark:text-rose-400 cursor-pointer">
                      Delete
                    </button>
                  </div>
                }
              </div>

              <div class="divide-y divide-subtle">
                @for (api of (apisByFolder()[folder.id] || []); track api.id) {
                  <div class="px-5 py-3 flex items-center justify-between gap-4 hover:bg-surface-hover">
                    <div class="flex items-center gap-3 min-w-0">
                      <span class="text-[10px] font-bold px-2 py-0.5 rounded border shrink-0" [ngClass]="methodBadgeClass(api.method)">
                        {{ api.method }}
                      </span>
                      <div class="min-w-0">
                        <p class="text-xs font-bold text-main truncate">{{ api.name }}</p>
                        <p class="text-[11px] font-mono text-muted truncate">{{ api.url }}</p>
                      </div>
                    </div>
                    @if (canEdit()) {
                      <div class="flex items-center gap-2 shrink-0">
                        <button type="button" (click)="openEditApi(api)" class="px-2.5 py-1 text-xs font-semibold bg-subtle border border-app rounded-lg text-secondary hover:text-main cursor-pointer">
                          Edit
                        </button>
                        <button type="button" (click)="deleteApi(api)" class="px-2.5 py-1 text-xs font-semibold bg-rose-500/10 border border-rose-500/20 rounded-lg text-rose-600 dark:text-rose-400 cursor-pointer">
                          Delete
                        </button>
                      </div>
                    }
                  </div>
                } @empty {
                  <p class="px-5 py-4 text-xs text-muted">No APIs in this folder.</p>
                }
              </div>
            </div>
          }
        </div>
      }

      @if (showFolderModal() && canEdit()) {
        <div class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div class="w-full max-w-md bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-xl">
            <h2 class="text-base font-bold text-main">{{ editingFolderId() ? 'Rename Folder' : 'Create Folder' }}</h2>
            <input type="text" [ngModel]="folderFormName()" (ngModelChange)="folderFormName.set($event)" placeholder="Folder Name" class="w-full px-3 py-2 text-xs bg-subtle border border-app rounded-xl text-main" />
            <div class="flex justify-end gap-2">
              <button type="button" (click)="showFolderModal.set(false)" class="px-4 py-2 text-xs bg-surface border border-app rounded-xl text-secondary cursor-pointer">Cancel</button>
              <button type="button" (click)="saveFolder()" class="px-4 py-2 text-xs font-semibold bg-bhagwa-600 hover:bg-bhagwa-700 text-white rounded-xl cursor-pointer">Save</button>
            </div>
          </div>
        </div>
      }

      @if (showApiModal() && canEdit()) {
        <div class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4">
          <div class="w-full max-w-md bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-xl">
            <h2 class="text-base font-bold text-main">{{ editingApiId() ? 'Edit API' : 'Create API' }}</h2>
            <div class="space-y-3">
              <input type="text" [ngModel]="apiFormName()" (ngModelChange)="apiFormName.set($event)" placeholder="API Name" class="w-full px-3 py-2 text-xs bg-subtle border border-app rounded-xl text-main" />
              <div class="flex gap-2">
                <select [ngModel]="apiFormMethod()" (ngModelChange)="apiFormMethod.set($event)" class="px-3 py-2 text-xs font-bold bg-subtle border border-app rounded-xl text-main">
                  @for (m of httpMethods; track m) {
                    <option [value]="m">{{ m }}</option>
                  }
                </select>
                <input type="text" [ngModel]="apiFormUrl()" (ngModelChange)="apiFormUrl.set($event)" placeholder="http://localhost:8080/..." class="flex-1 px-3 py-2 text-xs font-mono bg-subtle border border-app rounded-xl text-main" />
              </div>
            </div>
            <div class="flex justify-end gap-2">
              <button type="button" (click)="showApiModal.set(false)" class="px-4 py-2 text-xs bg-surface border border-app rounded-xl text-secondary cursor-pointer">Cancel</button>
              <button type="button" (click)="saveApi()" class="px-4 py-2 text-xs font-semibold bg-bhagwa-600 hover:bg-bhagwa-700 text-white rounded-xl cursor-pointer">Save</button>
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

  readonly httpMethods: HttpMethod[] = ['GET', 'POST', 'PUT', 'PATCH', 'DELETE', 'HEAD', 'OPTIONS'];

  readonly projects = signal<ProjectDto[]>([]);
  readonly selectedProjectId = signal<string | null>(null);
  readonly currentRole = signal<ProjectMemberRole | null>(null);
  readonly folders = signal<FolderDto[]>([]);
  readonly apisByFolder = signal<Record<string, ApiEndpointDto[]>>({});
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
    this.workspaceService.getFolders(projectId).subscribe({
      next: (list) => {
        this.folders.set(list);
        list.forEach((f) => this.loadApis(f.id));
      },
    });
  }

  loadApis(folderId: string): void {
    this.workspaceService.getApisByFolder(folderId).subscribe({
      next: (apis) => this.apisByFolder.update((prev) => ({ ...prev, [folderId]: apis })),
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
          this.selectProject(projectId);
          this.statusMessage.set('Folder updated');
        },
        error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to update folder'),
      });
    } else {
      this.workspaceService.createFolder({ projectId, name }).subscribe({
        next: () => {
          this.showFolderModal.set(false);
          this.selectProject(projectId);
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
        if (projectId) this.selectProject(projectId);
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
    const folderId = this.apiTargetFolderId();
    const name = this.apiFormName().trim();
    const url = this.apiFormUrl().trim();
    if (!folderId || !name || !url) return;

    const id = this.editingApiId();
    if (id) {
      this.workspaceService
        .updateApi(id, { name, method: this.apiFormMethod(), url })
        .subscribe({
          next: () => {
            this.showApiModal.set(false);
            this.loadApis(folderId);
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
            this.loadApis(folderId);
            this.statusMessage.set('API created');
          },
          error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to create API'),
        });
    }
  }

  deleteApi(api: ApiEndpointDto): void {
    this.workspaceService.deleteApi(api.id).subscribe({
      next: () => {
        this.loadApis(api.folderId);
        this.statusMessage.set('API deleted');
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to delete API'),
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
}
