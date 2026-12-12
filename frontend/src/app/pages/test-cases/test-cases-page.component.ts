import { CommonModule } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ApiEndpointDto,
  ProjectDto,
  ProjectMemberRole,
  TestCaseDto,
} from '../../core/models/workspace.models';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';

@Component({
  selector: 'app-test-cases-page',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="p-6 max-w-6xl mx-auto space-y-6">
      <div class="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 class="text-xl font-bold text-main">Test Cases</h1>
          <p class="text-xs text-secondary mt-0.5">
            Manage automated API test cases and expected status assertions.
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

          <select
            [ngModel]="selectedApiId()"
            (ngModelChange)="selectApi($event)"
            class="px-3 py-2 text-xs font-semibold bg-surface border border-app rounded-xl text-main"
          >
            @if (apis().length === 0) {
              <option [ngValue]="null">No APIs in project</option>
            }
            @for (api of apis(); track api.id) {
              <option [value]="api.id">{{ api.method }} - {{ api.name }}</option>
            }
          </select>

          @if (currentRole()) {
            <span class="text-[10px] font-bold uppercase px-2 py-1 rounded-lg bg-bhagwa-500/10 text-bhagwa border border-bhagwa-500/25">
              {{ currentRole() }}
            </span>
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

      @if (canEdit() && selectedApiId()) {
        <div class="bg-surface border border-app rounded-2xl p-4 flex flex-wrap items-center gap-3">
          <input
            type="text"
            [ngModel]="newName()"
            (ngModelChange)="newName.set($event)"
            placeholder="New test case name..."
            class="flex-1 min-w-[200px] px-3 py-2 text-xs bg-subtle border border-app rounded-xl text-main"
          />
          <input
            type="number"
            [ngModel]="newStatus()"
            (ngModelChange)="newStatus.set($event)"
            placeholder="Expected Status (200)"
            class="w-36 px-3 py-2 text-xs bg-subtle border border-app rounded-xl text-main"
          />
          <button
            type="button"
            (click)="createTestCase()"
            class="px-4 py-2 bg-bhagwa-600 hover:bg-bhagwa-700 text-white text-xs font-semibold rounded-xl cursor-pointer"
          >
            + Add Test Case
          </button>
        </div>
      }

      @if (!selectedApiId()) {
        <div class="bg-surface border border-app rounded-2xl p-10 text-center text-xs text-muted">
          Create a folder and API first to manage its test cases.
        </div>
      } @else if (testCases().length === 0) {
        <div class="bg-surface border border-app rounded-2xl p-10 text-center text-xs text-muted">
          No test cases for this API yet.
        </div>
      } @else {
        <div class="bg-surface border border-app rounded-2xl overflow-hidden divide-y divide-subtle">
          @for (tc of testCases(); track tc.id) {
            <div class="px-5 py-3.5 flex items-center justify-between gap-4 hover:bg-surface-hover">
              <div class="flex items-center gap-3">
                @if (canEdit()) {
                  <input
                    type="checkbox"
                    [checked]="tc.enabled"
                    (change)="toggleEnabled(tc)"
                    class="rounded cursor-pointer"
                  />
                }
                <div>
                  <p class="text-xs font-bold text-main" [class.opacity-50]="!tc.enabled">{{ tc.name }}</p>
                  @if (tc.expectedStatus) {
                    <span class="text-[10px] font-bold px-2 py-0.5 rounded bg-emerald-500/10 text-emerald-600 dark:text-emerald-400">
                      Expected {{ tc.expectedStatus }}
                    </span>
                  }
                </div>
              </div>
              @if (canEdit()) {
                <button
                  type="button"
                  (click)="deleteTestCase(tc.id)"
                  class="px-2.5 py-1 text-xs font-semibold bg-rose-500/10 border border-rose-500/20 rounded-lg text-rose-600 dark:text-rose-400 cursor-pointer"
                >
                  Delete
                </button>
              }
            </div>
          }
        </div>
      }
    </div>
  `,
})
export class TestCasesPageComponent implements OnInit {
  private readonly workspaceService = inject(WorkspaceService);
  private readonly authService = inject(AuthService);

  readonly projects = signal<ProjectDto[]>([]);
  readonly selectedProjectId = signal<string | null>(null);
  readonly currentRole = signal<ProjectMemberRole | null>(null);
  readonly apis = signal<ApiEndpointDto[]>([]);
  readonly selectedApiId = signal<string | null>(null);
  readonly testCases = signal<TestCaseDto[]>([]);

  readonly newName = signal<string>('');
  readonly newStatus = signal<number>(200);
  readonly statusMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);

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
    this.apis.set([]);
    this.selectedApiId.set(null);
    this.testCases.set([]);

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
      next: (folders) => {
        folders.forEach((f) => {
          this.workspaceService.getApisByFolder(f.id).subscribe({
            next: (folderApis) => {
              this.apis.update((prev) => [...prev, ...folderApis]);
              if (!this.selectedApiId() && folderApis.length > 0) {
                this.selectApi(folderApis[0].id);
              }
            },
          });
        });
      },
    });
  }

  selectApi(apiId: string | null): void {
    this.selectedApiId.set(apiId);
    if (!apiId) {
      this.testCases.set([]);
      return;
    }
    this.workspaceService.getTestCases(apiId).subscribe({
      next: (list) => this.testCases.set(list),
    });
  }

  createTestCase(): void {
    const apiId = this.selectedApiId();
    const name = this.newName().trim();
    if (!apiId || !name) return;

    this.workspaceService
      .createTestCase({ apiId, name, expectedStatus: this.newStatus() })
      .subscribe({
        next: (created) => {
          this.newName.set('');
          this.testCases.update((prev) => [...prev, created]);
          this.statusMessage.set('Test case created');
        },
        error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to create test case'),
      });
  }

  toggleEnabled(tc: TestCaseDto): void {
    this.workspaceService.updateTestCase(tc.id, { enabled: !tc.enabled }).subscribe({
      next: (updated) => {
        this.testCases.update((prev) => prev.map((t) => (t.id === updated.id ? updated : t)));
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to update test case'),
    });
  }

  deleteTestCase(id: string): void {
    this.workspaceService.deleteTestCase(id).subscribe({
      next: () => {
        this.testCases.update((prev) => prev.filter((t) => t.id !== id));
        this.statusMessage.set('Test case deleted');
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to delete test case'),
    });
  }
}
