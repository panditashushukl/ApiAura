import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ApiEndpointDto,
  ProjectDto,
  ProjectMemberRole,
  TestCaseDto,
  TestSuiteRunResponse,
} from '../../core/models/workspace.models';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';
import { EmptyStateComponent } from '../../shared/ui/empty-state.component';
import { methodBadgeClass, statusBadgeClass } from '../../shared/ui/http-badges.util';
import { BreadcrumbItem, PageHeaderComponent } from '../../shared/ui/page-header.component';
import { StatusBannerComponent } from '../../shared/ui/status-banner.component';

@Component({
  selector: 'app-test-cases-page',
  standalone: true,
  imports: [CommonModule, FormsModule, PageHeaderComponent, StatusBannerComponent, EmptyStateComponent],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="h-full flex flex-col bg-app overflow-y-auto">
      <app-page-header
        title="Test Cases"
        subtitle="Manage and execute automated API test suites and status assertions."
        icon="✓"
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

        @if (selectedApiId() && testCases().length > 0) {
          <button
            type="button"
            [disabled]="isRunning()"
            (click)="runAllTests()"
            class="btn-bhagwa px-4 py-2 text-xs rounded-xl shadow-sm cursor-pointer"
          >
            {{ isRunning() ? 'Running...' : '▶ Run All Tests' }}
          </button>
        }
      </app-page-header>

      <app-status-banner
        [successMessage]="statusMessage()"
        [errorMessage]="errorMessage()"
        (dismiss)="statusMessage.set(null); errorMessage.set(null)"
      ></app-status-banner>

      <div class="p-4 sm:p-6 max-w-6xl w-full mx-auto space-y-5">
        <!-- API Selector Bar -->
        @if (apis().length > 0) {
          <div class="bg-surface border border-app rounded-2xl p-4 flex flex-wrap items-center justify-between gap-3">
            <div class="flex flex-wrap items-center gap-2.5 min-w-0 flex-1">
              <span class="text-[10px] font-extrabold uppercase tracking-wider text-muted shrink-0">Target API</span>
              @if (selectedApi(); as api) {
                <span
                  class="text-[10px] font-bold px-2 py-0.5 rounded border shrink-0"
                  [ngClass]="methodClass(api.method)"
                >
                  {{ api.method }}
                </span>
              }
              <select
                [ngModel]="selectedApiId()"
                (ngModelChange)="selectApi($event)"
                aria-label="Select target API endpoint"
                class="input-aura px-3 py-2 text-xs font-semibold max-w-md flex-1 min-w-[200px]"
              >
                @for (api of apis(); track api.id) {
                  <option [value]="api.id">{{ api.method }} — {{ api.name }}</option>
                }
              </select>
            </div>
            @if (selectedApi(); as api) {
              <p class="text-[11px] font-mono text-muted truncate max-w-md">{{ api.url }}</p>
            }
          </div>
        }

        @if (canEdit() && selectedApiId()) {
          <div class="bg-surface border border-app rounded-2xl p-4 flex flex-col sm:flex-row sm:items-center gap-3">
            <input
              type="text"
              [ngModel]="newName()"
              (ngModelChange)="newName.set($event)"
              (keydown.enter)="createTestCase()"
              placeholder="New test case name (e.g. Returns 200 with valid token)..."
              class="input-aura flex-1 min-w-[200px] px-3.5 py-2 text-xs"
            />
            <div class="flex items-center gap-2">
              <input
                type="number"
                [ngModel]="newStatus()"
                (ngModelChange)="newStatus.set(+$event || 200)"
                placeholder="Expected Status"
                aria-label="Expected HTTP status code"
                class="input-aura w-28 px-3 py-2 text-xs font-mono"
              />
              <button
                type="button"
                [disabled]="!newName().trim()"
                (click)="createTestCase()"
                class="btn-bhagwa px-4 py-2 text-xs rounded-xl cursor-pointer shrink-0"
              >
                + Add Test Case
              </button>
            </div>
          </div>
        }

        @if (isLoadingApis()) {
          <div class="bg-surface border border-app rounded-2xl p-8 text-center text-xs text-muted">
            Loading project APIs...
          </div>
        } @else if (!selectedApiId()) {
          <app-empty-state
            icon="⬡"
            title="No APIs in this project yet"
            message="Create a folder and add at least one HTTP endpoint before writing automated test cases."
            actionLabel="Open Folders & APIs →"
            actionRoute="/collections"
          ></app-empty-state>
        } @else if (testCases().length === 0) {
          <app-empty-state
            icon="✓"
            title="No test cases yet"
            message="Add an expected status assertion above to verify this endpoint automatically."
          ></app-empty-state>
        } @else {
          <div class="bg-surface border border-app rounded-2xl overflow-hidden divide-y divide-subtle">
            @for (tc of testCases(); track tc.id) {
              <div class="px-5 py-3.5 flex flex-wrap items-center justify-between gap-4 hover:bg-surface-hover transition-colors">
                <div class="flex items-center gap-3 min-w-0">
                  @if (canEdit()) {
                    <input
                      type="checkbox"
                      [checked]="tc.enabled"
                      (change)="toggleEnabled(tc)"
                      class="w-4 h-4 rounded cursor-pointer shrink-0"
                      [attr.aria-label]="'Toggle test case ' + tc.name"
                    />
                  }
                  <div class="min-w-0 space-y-1">
                    <p class="text-xs font-bold text-main truncate" [class.opacity-50]="!tc.enabled">
                      {{ tc.name }}
                    </p>
                    @if (tc.expectedStatus) {
                      <span
                        class="inline-block text-[10px] font-bold px-2 py-0.5 rounded border"
                        [ngClass]="statusClass(tc.expectedStatus)"
                      >
                        Expected HTTP {{ tc.expectedStatus }}
                      </span>
                    }
                  </div>
                </div>
                @if (canEdit()) {
                  <button
                    type="button"
                    (click)="deleteTestCase(tc.id)"
                    class="px-2.5 py-1 text-xs font-semibold bg-rose-500/10 hover:bg-rose-500/20 border border-rose-500/25 rounded-lg text-rose-600 dark:text-rose-400 cursor-pointer shrink-0"
                  >
                    Delete
                  </button>
                }
              </div>
            }
          </div>
        }

        <!-- Test Suite Run Results -->
        @if (runReport(); as report) {
          <div class="bg-surface border border-app rounded-2xl p-5 space-y-4">
            <div class="flex flex-wrap items-center justify-between gap-2 border-b border-subtle pb-3">
              <div class="flex items-center gap-3 text-xs">
                <span
                  class="px-2.5 py-1 rounded-lg border font-bold"
                  [ngClass]="
                    report.failedTests === 0
                      ? 'text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border-emerald-500/20'
                      : 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20'
                  "
                >
                  {{ report.passedTests }}/{{ report.totalTests }} Passed
                </span>
                <span class="text-muted">
                  Total Time: <strong class="text-main font-mono">{{ report.totalDurationMs }} ms</strong>
                </span>
              </div>
            </div>

            <div class="space-y-2">
              @for (r of report.results; track r.testCaseId) {
                <div class="p-3.5 rounded-xl border border-app bg-app text-xs space-y-1.5">
                  <div class="flex flex-wrap items-center justify-between gap-2">
                    <div class="flex items-center gap-2 min-w-0">
                      <span
                        class="text-[10px] font-bold px-2 py-0.5 rounded border shrink-0"
                        [ngClass]="
                          r.passed
                            ? 'text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border-emerald-500/20'
                            : 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20'
                        "
                      >
                        {{ r.passed ? 'PASS' : 'FAIL' }}
                      </span>
                      <span class="font-bold text-main truncate">{{ r.testCaseName }}</span>
                    </div>
                    <div class="flex items-center gap-2 text-muted shrink-0">
                      <span
                        class="text-[10px] font-bold px-2 py-0.5 rounded border"
                        [ngClass]="statusClass(r.actualStatus)"
                      >
                        HTTP {{ r.actualStatus ?? '-' }}
                      </span>
                      <span class="text-[11px]">(expected {{ r.expectedStatus ?? '-' }})</span>
                      <span class="font-mono">{{ r.durationMs }} ms</span>
                    </div>
                  </div>
                  @for (err of r.assertionErrors; track $index) {
                    <p class="text-[11px] font-mono text-rose-600 dark:text-rose-400">✕ {{ err }}</p>
                  }
                </div>
              }
            </div>
          </div>
        }
      </div>
    </div>
  `,
})
export class TestCasesPageComponent implements OnInit {
  private readonly workspaceService = inject(WorkspaceService);
  private readonly authService = inject(AuthService);

  private projectLoadSeq = 0;

  readonly breadcrumbs: BreadcrumbItem[] = [
    { label: 'Platform', route: '/workspace' },
    { label: 'Quality' },
    { label: 'Test Cases' },
  ];

  readonly projects = signal<ProjectDto[]>([]);
  readonly selectedProjectId = signal<string | null>(null);
  readonly currentRole = signal<ProjectMemberRole | null>(null);
  readonly apis = signal<ApiEndpointDto[]>([]);
  readonly selectedApiId = signal<string | null>(null);
  readonly testCases = signal<TestCaseDto[]>([]);
  readonly isLoadingApis = signal<boolean>(false);

  readonly newName = signal<string>('');
  readonly newStatus = signal<number>(200);
  readonly isRunning = signal<boolean>(false);
  readonly runReport = signal<TestSuiteRunResponse | null>(null);
  readonly statusMessage = signal<string | null>(null);
  readonly errorMessage = signal<string | null>(null);

  readonly methodClass = methodBadgeClass;
  readonly statusClass = statusBadgeClass;

  readonly selectedApi = computed(() => {
    const id = this.selectedApiId();
    return this.apis().find((a) => a.id === id) ?? null;
  });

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

  onMobileProjectChange(projectId: string): void {
    if (projectId) this.workspaceService.activeProjectId.set(projectId);
  }

  selectProject(projectId: string): void {
    const seq = ++this.projectLoadSeq;
    this.selectedProjectId.set(projectId);
    if (this.workspaceService.activeProjectId() !== projectId) {
      this.workspaceService.activeProjectId.set(projectId);
    }
    this.apis.set([]);
    this.selectedApiId.set(null);
    this.testCases.set([]);
    this.runReport.set(null);
    this.currentRole.set(null);
    this.isLoadingApis.set(true);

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

    this.workspaceService.getApisByProject(projectId).subscribe({
      next: (projectApis) => {
        if (seq !== this.projectLoadSeq) return;
        this.apis.set(projectApis);
        this.isLoadingApis.set(false);
        if (projectApis.length > 0) {
          this.selectApi(projectApis[0].id);
        }
      },
      error: () => {
        if (seq !== this.projectLoadSeq) return;
        this.apis.set([]);
        this.isLoadingApis.set(false);
      },
    });
  }

  selectApi(apiId: string | null): void {
    this.selectedApiId.set(apiId);
    this.runReport.set(null);
    if (!apiId) {
      this.testCases.set([]);
      return;
    }
    this.workspaceService.getTestCases(apiId).subscribe({
      next: (list) => this.testCases.set(list),
      error: () => this.testCases.set([]),
    });
  }

  runAllTests(): void {
    const apiId = this.selectedApiId();
    if (!apiId) return;
    this.isRunning.set(true);
    this.errorMessage.set(null);
    this.workspaceService.runApiTests(apiId).subscribe({
      next: (report) => {
        this.runReport.set(report);
        this.isRunning.set(false);
      },
      error: (err) => {
        this.isRunning.set(false);
        this.errorMessage.set(err?.error?.message || 'Failed to run tests');
      },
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
