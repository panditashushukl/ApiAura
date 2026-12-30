import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { forkJoin } from 'rxjs';
import {
  AiUsageEventDto,
  AiUsageSummaryDto,
  ModelDescriptorDto,
  ProviderHealthResponseDto,
} from '../../core/models/ai.models';
import { AiChatService } from '../../core/services/ai-chat.service';
import { DataTableComponent } from '../../shared/data-table/data-table.component';
import {
  DataTableColumn,
  DataTableConfig,
  DataTableFilterDef,
  DataTablePage,
  DataTableQuery,
} from '../../shared/data-table/data-table.models';

@Component({
  selector: 'app-ai-usage-dashboard-page',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterLink, DataTableComponent],
  templateUrl: './ai-usage-dashboard-page.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AiUsageDashboardPageComponent implements OnInit {
  private readonly aiChatService = inject(AiChatService);

  readonly windowHours = signal<number>(24);
  readonly summary = signal<AiUsageSummaryDto | null>(null);
  readonly health = signal<ProviderHealthResponseDto | null>(null);
  readonly models = signal<ModelDescriptorDto[]>([]);
  readonly isLoadingOverview = signal<boolean>(false);
  readonly overviewError = signal<string | null>(null);

  readonly eventsPage = signal<DataTablePage<AiUsageEventDto> | null>(null);
  readonly isLoadingEvents = signal<boolean>(false);
  readonly eventsError = signal<string | null>(null);
  private lastQuery: DataTableQuery = {
    page: 0,
    size: 25,
    cursor: null,
    search: '',
    sortField: 'createdAt',
    sortDirection: 'desc',
    filters: {},
  };

  readonly groqSharePercent = computed(() => {
    const s = this.summary();
    if (!s || s.totalRequests === 0) return 0;
    return Math.round((s.groqRequests / s.totalRequests) * 100);
  });

  readonly geminiSharePercent = computed(() => {
    const s = this.summary();
    if (!s || s.totalRequests === 0) return 0;
    return Math.round((s.geminiRequests / s.totalRequests) * 100);
  });

  readonly tableConfig: DataTableConfig = {
    id: 'ai-usage-events-table',
    searchPlaceholder: 'Filter by model ID...',
    paginationMode: 'offset',
    pageSizeOptions: [10, 25, 50],
    defaultPageSize: 25,
    defaultSortField: 'createdAt',
    defaultSortDirection: 'desc',
    selectionMode: 'none',
    emptyTitle: 'No AI usage events yet',
    emptyMessage: 'Execute an AI Copilot turn to populate live Groq and Gemini routing telemetry.',
  };

  readonly tableColumns: DataTableColumn<AiUsageEventDto>[] = [
    { key: 'provider', label: 'Provider', width: '96px' },
    { key: 'modelId', label: 'Model' },
    { key: 'taskCapability', label: 'Capability', hideOnMobile: true },
    { key: 'totalTokens', label: 'Tokens', align: 'right', format: (r) => r.totalTokens.toLocaleString() },
    { key: 'latencyMs', label: 'Latency', align: 'right', format: (r) => `${r.latencyMs} ms` },
    {
      key: 'success',
      label: 'Status',
      align: 'center',
      format: (r) => (r.cacheHit ? 'CACHE HIT' : r.rateLimited ? '429 LIMIT' : r.success ? (r.fallbackUsed ? 'FALLBACK OK' : 'OK') : r.errorCategory || 'FAILED'),
    },
    { key: 'createdAt', label: 'Time', format: (r) => new Date(r.createdAt).toLocaleString(), hideOnMobile: true },
  ];

  readonly tableFilters: DataTableFilterDef[] = [
    {
      key: 'provider',
      label: 'Providers',
      options: [
        { label: 'Groq', value: 'GROQ' },
        { label: 'Gemini', value: 'GEMINI' },
      ],
    },
    {
      key: 'success',
      label: 'Statuses',
      options: [
        { label: 'Success', value: 'true' },
        { label: 'Failed', value: 'false' },
      ],
    },
    {
      key: 'fallbackUsed',
      label: 'Routing',
      options: [
        { label: 'Fallback Used', value: 'true' },
        { label: 'Primary Route', value: 'false' },
      ],
    },
  ];

  ngOnInit(): void {
    this.loadOverview(false);
    this.loadEvents(this.lastQuery);
  }

  onWindowChange(hours: number): void {
    this.windowHours.set(Number(hours));
    this.loadOverview(true);
  }

  refreshAll(): void {
    this.loadOverview(true);
    this.loadEvents(this.lastQuery);
  }

  loadOverview(forceRefresh: boolean): void {
    this.isLoadingOverview.set(true);
    this.overviewError.set(null);

    forkJoin({
      summary: this.aiChatService.getUsageSummary(this.windowHours(), forceRefresh),
      health: this.aiChatService.getProviderHealth(forceRefresh),
      models: this.aiChatService.getModels(forceRefresh),
    }).subscribe({
      next: ({ summary, health, models }) => {
        this.summary.set(summary);
        this.health.set(health);
        this.models.set(models);
        this.isLoadingOverview.set(false);
      },
      error: (err) => {
        this.isLoadingOverview.set(false);
        this.overviewError.set(err?.error?.message || 'Failed to load AI provider telemetry.');
      },
    });
  }

  onQueryChange(query: DataTableQuery): void {
    this.lastQuery = query;
    this.loadEvents(query);
  }

  loadEvents(query: DataTableQuery): void {
    this.isLoadingEvents.set(true);
    this.eventsError.set(null);

    const successFilter = query.filters['success'];
    const fallbackFilter = query.filters['fallbackUsed'];

    this.aiChatService
      .getUsageEvents({
        provider: query.filters['provider'] || undefined,
        modelId: query.search || undefined,
        success: successFilter === 'true' ? true : successFilter === 'false' ? false : null,
        fallbackUsed: fallbackFilter === 'true' ? true : fallbackFilter === 'false' ? false : null,
        page: query.page,
        size: query.size,
      })
      .subscribe({
        next: (res) => {
          this.eventsPage.set({
            content: res.content,
            page: res.page,
            size: res.size,
            totalElements: res.totalElements,
            totalPages: res.totalPages,
            hasPrev: !res.first,
            hasNext: !res.last,
          });
          this.isLoadingEvents.set(false);
        },
        error: (err) => {
          this.isLoadingEvents.set(false);
          this.eventsError.set(err?.error?.message || 'Failed to load AI usage events.');
        },
      });
  }

  retryEvents(): void {
    this.loadEvents(this.lastQuery);
  }

  circuitBadgeClass(state: string): string {
    switch (state) {
      case 'CLOSED':
        return 'text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border-emerald-500/20';
      case 'HALF_OPEN':
        return 'text-amber-600 dark:text-amber-400 bg-amber-500/10 border-amber-500/25';
      default:
        return 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20';
    }
  }
}
