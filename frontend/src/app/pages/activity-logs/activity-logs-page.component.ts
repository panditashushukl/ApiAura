import { CommonModule } from '@angular/common';
import { Component, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Subject, Subscription, debounceTime, distinctUntilChanged, switchMap, timer } from 'rxjs';
import {
  ActivityAuditLogDto,
  AsyncJobDto,
  AuditAction,
  AuditEntityType,
  AuditPageResponse,
  ProjectDto,
  ProjectMemberRole,
} from '../../core/models/workspace.models';
import { AuthService } from '../../core/services/auth.service';
import { WorkspaceService } from '../../core/services/workspace.service';

@Component({
  selector: 'app-activity-logs-page',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './activity-logs-page.component.html',
})
export class ActivityLogsPageComponent implements OnInit, OnDestroy {
  private readonly workspaceService = inject(WorkspaceService);
  private readonly authService = inject(AuthService);
  private readonly search$ = new Subject<string>();
  private searchSub?: Subscription;
  private activeLoadSub?: Subscription;
  private jobPollSub?: Subscription;

  readonly entityTypes: AuditEntityType[] = [
    'PROJECT',
    'PROJECT_MEMBER',
    'ENVIRONMENT',
    'FOLDER',
    'API',
    'TEST_CASE',
    'SCRIPT',
    'WORKBENCH',
    'WORKFLOW',
    'MONITOR',
  ];

  readonly actions: AuditAction[] = [
    'CREATED',
    'UPDATED',
    'DELETED',
    'EXECUTED',
    'MEMBER_ADDED',
    'MEMBER_REMOVED',
    'IMPORTED',
    'ENABLED',
    'DISABLED',
  ];

  readonly roles = ['OWNER', 'EDITOR', 'MEMBER', 'VIEWER', 'SUPER_ADMIN', 'SYSTEM'];

  readonly projects = signal<ProjectDto[]>([]);
  readonly selectedProjectId = signal<string | null>(null);
  readonly currentRole = signal<ProjectMemberRole | null>(null);

  readonly filterEntityType = signal<AuditEntityType | ''>('');
  readonly filterRole = signal<string>('');
  readonly filterAction = signal<AuditAction | ''>('');
  readonly filterSearch = signal<string>('');
  readonly page = signal<number>(0);

  readonly cursorMode = signal<boolean>(false);
  readonly cursorStack = signal<(string | null)[]>([]);
  readonly currentCursor = signal<string | null>(null);
  readonly nextCursor = signal<string | null>(null);
  readonly hasNextCursor = signal<boolean>(false);

  readonly auditPage = signal<AuditPageResponse | null>(null);
  readonly expandedLogIds = signal<Set<string>>(new Set());
  readonly isLoading = signal<boolean>(false);
  readonly errorMessage = signal<string | null>(null);
  readonly exportJob = signal<AsyncJobDto | null>(null);

  readonly isAdminOrSuperAdmin = computed(() => this.authService.isAdmin());

  ngOnInit(): void {
    this.searchSub = this.search$
      .pipe(debounceTime(300), distinctUntilChanged())
      .subscribe((term) => {
        this.filterSearch.set(term);
        this.applyFilters();
      });

    this.workspaceService.getAuditProjects().subscribe({
      next: (list) => {
        this.projects.set(list);
        const preferred = this.workspaceService.activeProjectId();
        const target = list.find((p) => p.id === preferred)?.id ?? list[0]?.id ?? null;
        if (target) this.selectProject(target);
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to load auditable projects'),
    });
  }

  ngOnDestroy(): void {
    this.searchSub?.unsubscribe();
    this.activeLoadSub?.unsubscribe();
    this.jobPollSub?.unsubscribe();
  }

  selectProject(projectId: string): void {
    this.selectedProjectId.set(projectId);
    this.workspaceService.activeProjectId.set(projectId);
    this.resetPaging();

    const userId = this.authService.currentUser()?.id;
    if (userId) {
      this.workspaceService.getProjectMembers(projectId).subscribe({
        next: (members) => {
          const me = members.find((m) => m.userId === userId);
          this.currentRole.set(me ? me.role : null);
        },
        error: () => this.currentRole.set(null),
      });
    }

    this.loadLogs();
  }

  onSearchChanged(value: string): void {
    this.filterSearch.set(value);
    this.search$.next(value.trim());
  }

  toggleCursorMode(): void {
    this.cursorMode.update((v) => !v);
    this.resetPaging();
    this.loadLogs();
  }

  applyFilters(): void {
    this.resetPaging();
    this.loadLogs();
  }

  loadLogs(): void {
    const projectId = this.selectedProjectId();
    if (!projectId) return;

    this.activeLoadSub?.unsubscribe();
    this.isLoading.set(true);
    this.errorMessage.set(null);

    if (this.cursorMode()) {
      this.activeLoadSub = this.workspaceService
        .getProjectAuditLogsCursor(projectId, {
          entityType: this.filterEntityType(),
          actorRole: this.filterRole(),
          action: this.filterAction(),
          search: this.filterSearch(),
          cursor: this.currentCursor(),
          size: 25,
        })
        .subscribe({
          next: (res) => {
            this.nextCursor.set(res.nextCursor);
            this.hasNextCursor.set(res.hasNext);
            this.auditPage.set({
              content: res.content,
              page: this.page(),
              size: res.size,
              totalElements: res.totalElements ?? res.content.length,
              totalPages: res.hasNext ? this.page() + 2 : this.page() + 1,
              first: this.cursorStack().length === 0,
              last: !res.hasNext,
            });
            this.isLoading.set(false);
          },
          error: (err) => {
            this.isLoading.set(false);
            this.errorMessage.set(err?.error?.message || 'Failed to load activity logs');
          },
        });
      return;
    }

    this.activeLoadSub = this.workspaceService
      .getProjectAuditLogs(projectId, {
        entityType: this.filterEntityType(),
        actorRole: this.filterRole(),
        action: this.filterAction(),
        search: this.filterSearch(),
        page: this.page(),
        size: 25,
      })
      .subscribe({
        next: (res) => {
          this.auditPage.set(res);
          this.isLoading.set(false);
        },
        error: (err) => {
          this.isLoading.set(false);
          this.errorMessage.set(err?.error?.message || 'Failed to load activity logs');
        },
      });
  }

  prevPage(): void {
    if (this.cursorMode()) {
      const stack = this.cursorStack();
      if (stack.length === 0) return;
      this.cursorStack.set(stack.slice(0, -1));
      this.currentCursor.set(stack[stack.length - 1]);
      this.page.update((p) => Math.max(0, p - 1));
      this.loadLogs();
      return;
    }
    if (this.page() > 0) {
      this.page.update((p) => p - 1);
      this.loadLogs();
    }
  }

  nextPage(): void {
    if (this.cursorMode()) {
      if (!this.hasNextCursor()) return;
      this.cursorStack.update((s) => [...s, this.currentCursor()]);
      this.currentCursor.set(this.nextCursor());
      this.page.update((p) => p + 1);
      this.loadLogs();
      return;
    }
    if (this.auditPage() && !this.auditPage()!.last) {
      this.page.update((p) => p + 1);
      this.loadLogs();
    }
  }

  toggleExpand(id: string): void {
    this.expandedLogIds.update((set) => {
      const next = new Set(set);
      if (next.has(id)) next.delete(id);
      else next.add(id);
      return next;
    });
  }

  exportCsv(): void {
    const projectId = this.selectedProjectId();
    if (!projectId || !this.isAdminOrSuperAdmin()) return;

    this.jobPollSub?.unsubscribe();
    this.workspaceService.exportProjectAuditAsync(projectId).subscribe({
      next: (job) => {
        this.exportJob.set(job);
        this.pollExportJob(job.id);
      },
      error: () => {
        // Fallback to direct CSV download if async job endpoint is unavailable
        this.workspaceService.exportProjectAuditCsv(projectId).subscribe({
          next: (csv) => this.triggerCsvDownload(csv, `audit-logs-${projectId}.csv`),
          error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to export CSV'),
        });
      },
    });
  }

  private pollExportJob(jobId: string): void {
    this.jobPollSub = timer(500, 1200)
      .pipe(switchMap(() => this.workspaceService.getAsyncJob(jobId)))
      .subscribe({
        next: (job) => {
          this.exportJob.set(job);
          if (job.status === 'COMPLETED') {
            this.jobPollSub?.unsubscribe();
            this.workspaceService.downloadAsyncJob(job.id).subscribe({
              next: (csv) => this.triggerCsvDownload(csv, job.fileName || `audit-logs-${jobId}.csv`),
              error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to download export'),
            });
          } else if (job.status === 'FAILED' || job.status === 'CANCELLED') {
            this.jobPollSub?.unsubscribe();
            this.errorMessage.set(job.errorMessage || 'Async CSV export failed');
          }
        },
        error: (err) => {
          this.jobPollSub?.unsubscribe();
          this.errorMessage.set(err?.error?.message || 'Failed to check export job status');
        },
      });
  }

  private triggerCsvDownload(csv: string, filename: string): void {
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.click();
    URL.revokeObjectURL(url);
  }

  private resetPaging(): void {
    this.page.set(0);
    this.cursorStack.set([]);
    this.currentCursor.set(null);
    this.nextCursor.set(null);
    this.hasNextCursor.set(false);
  }

  actionBadgeClass(action: AuditAction): string {
    switch (action) {
      case 'CREATED':
      case 'MEMBER_ADDED':
      case 'ENABLED':
        return 'text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border-emerald-500/20';
      case 'UPDATED':
      case 'REORDERED':
      case 'ROLE_CHANGED':
      case 'IMPORTED':
        return 'text-bhagwa-700 dark:text-bhagwa-400 bg-bhagwa-500/10 border-bhagwa-500/25';
      case 'DELETED':
      case 'MEMBER_REMOVED':
      case 'DISABLED':
        return 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20';
      case 'EXECUTED':
      default:
        return 'text-amber-600 dark:text-amber-400 bg-amber-500/10 border-amber-500/25';
    }
  }

  formatVal(v: unknown): string {
    if (v === null || v === undefined) return 'null';
    if (typeof v === 'object') return JSON.stringify(v);
    return String(v);
  }

  trackById(_idx: number, item: ActivityAuditLogDto): string {
    return item.id;
  }
}
