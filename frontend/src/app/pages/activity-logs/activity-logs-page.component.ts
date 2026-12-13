import { CommonModule } from '@angular/common';
import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  ActivityAuditLogDto,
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
export class ActivityLogsPageComponent implements OnInit {
  private readonly workspaceService = inject(WorkspaceService);
  private readonly authService = inject(AuthService);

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

  readonly auditPage = signal<AuditPageResponse | null>(null);
  readonly expandedLogIds = signal<Set<string>>(new Set());
  readonly isLoading = signal<boolean>(false);
  readonly errorMessage = signal<string | null>(null);

  readonly isAdminOrSuperAdmin = computed(() => this.authService.isAdmin());

  ngOnInit(): void {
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

  selectProject(projectId: string): void {
    this.selectedProjectId.set(projectId);
    this.workspaceService.activeProjectId.set(projectId);
    this.page.set(0);

    const userId = this.authService.currentUser()?.id;
    if (userId) {
      this.workspaceService.getProjectMembers(projectId).subscribe({
        next: (members) => {
          const me = members.find((m) => m.userId === userId);
          this.currentRole.set(me ? me.role : null);
        },
      });
    }

    this.loadLogs();
  }

  applyFilters(): void {
    this.page.set(0);
    this.loadLogs();
  }

  loadLogs(): void {
    const projectId = this.selectedProjectId();
    if (!projectId) return;

    this.isLoading.set(true);
    this.errorMessage.set(null);

    this.workspaceService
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
    if (this.page() > 0) {
      this.page.update((p) => p - 1);
      this.loadLogs();
    }
  }

  nextPage(): void {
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

    this.workspaceService.exportProjectAuditCsv(projectId).subscribe({
      next: (csv) => {
        const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = `audit-logs-${projectId}.csv`;
        a.click();
        URL.revokeObjectURL(url);
      },
      error: (err) => this.errorMessage.set(err?.error?.message || 'Failed to export CSV'),
    });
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
