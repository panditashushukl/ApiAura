import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  input,
  output,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Subject, debounceTime, distinctUntilChanged } from 'rxjs';
import {
  DataTableAction,
  DataTableColumn,
  DataTableConfig,
  DataTableFilterDef,
  DataTablePage,
  DataTableQuery,
  DataTableSortDirection,
  DataTableTemplateMap,
} from './data-table.models';

/**
 * Reusable, modular, server-driven Data Table designed for million-record datasets.
 * - Supports both offset and O(log N) keyset/cursor pagination
 * - Debounced search emitting typed `DataTableQuery` updates (consumer wires `switchMap` cancellation)
 * - Whitelisted sorting, multi-facet filters, column visibility & ordering
 * - Memory-bounded row selection (IDs only + explicit select-all-filtered flag)
 * - Responsive desktop table / mobile stacked card layout with skeleton loaders
 */
@Component({
  selector: 'app-data-table',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './data-table.component.html',
  styleUrl: './data-table.component.css',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DataTableComponent<T extends { id: string }> {
  private readonly destroyRef = inject(DestroyRef);
  private readonly searchSubject = new Subject<string>();

  readonly config = input.required<DataTableConfig>();
  readonly columns = input.required<DataTableColumn<T>[]>();
  readonly filters = input<DataTableFilterDef[]>([]);
  readonly actions = input<DataTableAction<T>[]>([]);
  readonly cellTemplates = input<DataTableTemplateMap<T>>({});
  readonly pageData = input<DataTablePage<T> | null>(null);
  readonly isLoading = input<boolean>(false);
  readonly errorMessage = input<string | null>(null);

  readonly queryChange = output<DataTableQuery>();
  readonly rowClick = output<T>();
  readonly actionClick = output<{ actionId: string; row: T }>();
  readonly selectionChange = output<{ selectedIds: string[]; allFiltered: boolean }>();
  readonly retry = output<void>();

  readonly searchText = signal<string>('');
  readonly page = signal<number>(0);
  readonly pageSize = signal<number>(25);
  readonly currentCursor = signal<string | null>(null);
  readonly cursorStack = signal<(string | null)[]>([]);
  readonly sortField = signal<string>('createdAt');
  readonly sortDirection = signal<DataTableSortDirection>('desc');
  readonly activeFilters = signal<Record<string, string>>({});

  readonly columnOrder = signal<string[]>([]);
  readonly hiddenColumns = signal<Set<string>>(new Set());
  readonly columnMenuOpen = signal<boolean>(false);

  readonly selectedIds = signal<Set<string>>(new Set());
  readonly selectAllFiltered = signal<boolean>(false);

  private initializedConfig = false;

  readonly skeletonRows = computed(() => Array.from({ length: Math.min(this.pageSize(), 6) }, (_, i) => i));

  readonly orderedColumns = computed<DataTableColumn<T>[]>(() => {
    const defs = this.columns();
    const order = this.columnOrder();
    if (order.length === 0) return defs;
    const byKey = new Map(defs.map((c) => [c.key, c]));
    const sorted: DataTableColumn<T>[] = [];
    for (const k of order) {
      const col = byKey.get(k);
      if (col) {
        sorted.push(col);
        byKey.delete(k);
      }
    }
    sorted.push(...byKey.values());
    return sorted;
  });

  readonly visibleColumns = computed<DataTableColumn<T>[]>(() => {
    const hidden = this.hiddenColumns();
    return this.orderedColumns().filter((c) => !hidden.has(c.key));
  });

  readonly rows = computed<T[]>(() => this.pageData()?.content ?? []);

  readonly allPageRowsSelected = computed<boolean>(() => {
    const current = this.rows();
    if (current.length === 0) return false;
    const sel = this.selectedIds();
    return current.every((r) => sel.has(r.id));
  });

  readonly totalSelectedCount = computed<number>(() => this.selectedIds().size);

  readonly paginationMode = computed(() => this.config().paginationMode ?? 'offset');

  readonly pageSizeOptions = computed(() => this.config().pageSizeOptions ?? [10, 25, 50, 100]);

  constructor() {
    this.searchSubject
      .pipe(debounceTime(300), distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((term) => {
        this.resetPaging();
        this.emitQuery(term);
      });

    effect(() => {
      const cfg = this.config();
      if (!this.initializedConfig) {
        this.initializedConfig = true;
        this.pageSize.set(cfg.defaultPageSize ?? 25);
        this.sortField.set(cfg.defaultSortField ?? 'createdAt');
        this.sortDirection.set(cfg.defaultSortDirection ?? 'desc');
      }
    });

    effect(() => {
      const cols = this.columns();
      if (this.columnOrder().length === 0 && cols.length > 0) {
        this.columnOrder.set(cols.map((c) => c.key));
        const initiallyHidden = new Set(cols.filter((c) => c.visible === false).map((c) => c.key));
        if (initiallyHidden.size > 0) {
          this.hiddenColumns.set(initiallyHidden);
        }
      }
    });
  }

  onSearchInput(value: string): void {
    this.searchText.set(value);
    this.searchSubject.next(value.trim());
  }

  clearSearch(): void {
    this.searchText.set('');
    this.resetPaging();
    this.emitQuery('');
  }

  onFilterChange(key: string, value: string): void {
    this.activeFilters.update((prev) => ({ ...prev, [key]: value }));
    this.resetPaging();
    this.emitQuery();
  }

  onSort(col: DataTableColumn<T>): void {
    if (!col.sortable) return;
    const field = col.sortField ?? col.key;
    if (this.sortField() === field) {
      this.sortDirection.update((d) => (d === 'asc' ? 'desc' : 'asc'));
    } else {
      this.sortField.set(field);
      this.sortDirection.set('asc');
    }
    this.resetPaging();
    this.emitQuery();
  }

  onPageSizeChange(newSize: number): void {
    this.pageSize.set(Number(newSize));
    this.resetPaging();
    this.emitQuery();
  }

  goToPrevPage(): void {
    if (this.paginationMode() === 'cursor') {
      const stack = this.cursorStack();
      if (stack.length === 0) return;
      const nextStack = stack.slice(0, -1);
      const prevCursor = stack[stack.length - 1];
      this.cursorStack.set(nextStack);
      this.currentCursor.set(prevCursor);
      this.page.update((p) => Math.max(0, p - 1));
      this.emitQuery();
      return;
    }
    if (this.page() > 0) {
      this.page.update((p) => p - 1);
      this.emitQuery();
    }
  }

  goToNextPage(): void {
    const data = this.pageData();
    if (!data?.hasNext) return;
    if (this.paginationMode() === 'cursor') {
      this.cursorStack.update((s) => [...s, this.currentCursor()]);
      this.currentCursor.set(data.nextCursor ?? null);
      this.page.update((p) => p + 1);
      this.emitQuery();
      return;
    }
    this.page.update((p) => p + 1);
    this.emitQuery();
  }

  toggleColumnVisibility(key: string): void {
    this.hiddenColumns.update((prev) => {
      const next = new Set(prev);
      if (next.has(key)) {
        next.delete(key);
      } else if (this.visibleColumns().length > 1) {
        next.add(key);
      }
      return next;
    });
  }

  moveColumn(key: string, direction: -1 | 1): void {
    this.columnOrder.update((order) => {
      const idx = order.indexOf(key);
      const target = idx + direction;
      if (idx < 0 || target < 0 || target >= order.length) return order;
      const copy = [...order];
      [copy[idx], copy[target]] = [copy[target], copy[idx]];
      return copy;
    });
  }

  toggleRowSelection(row: T, event?: Event): void {
    event?.stopPropagation();
    const mode = this.config().selectionMode ?? 'none';
    if (mode === 'none') return;
    this.selectAllFiltered.set(false);

    if (mode === 'single') {
      this.selectedIds.set(new Set([row.id]));
    } else {
      this.selectedIds.update((prev) => {
        const next = new Set(prev);
        if (next.has(row.id)) next.delete(row.id);
        else next.add(row.id);
        return next;
      });
    }
    this.emitSelection();
  }

  toggleSelectAllPage(): void {
    const current = this.rows();
    if (current.length === 0) return;
    this.selectAllFiltered.set(false);
    if (this.allPageRowsSelected()) {
      this.selectedIds.update((prev) => {
        const next = new Set(prev);
        for (const r of current) next.delete(r.id);
        return next;
      });
    } else {
      this.selectedIds.update((prev) => {
        const next = new Set(prev);
        for (const r of current) next.add(r.id);
        return next;
      });
    }
    this.emitSelection();
  }

  enableSelectAllFiltered(): void {
    this.selectAllFiltered.set(true);
    this.emitSelection();
  }

  clearSelection(): void {
    this.selectedIds.set(new Set());
    this.selectAllFiltered.set(false);
    this.emitSelection();
  }

  getCellValue(row: T, col: DataTableColumn<T>): string {
    if (col.format) return col.format(row);
    const val = (row as Record<string, unknown>)[col.key];
    if (val === null || val === undefined || val === '') return '—';
    return String(val);
  }

  visibleActions(row: T): DataTableAction<T>[] {
    return this.actions().filter((a) => !a.visible || a.visible(row));
  }

  onAction(action: DataTableAction<T>, row: T, event: Event): void {
    event.stopPropagation();
    if (action.disabled?.(row)) return;
    this.actionClick.emit({ actionId: action.id, row });
  }

  private resetPaging(): void {
    this.page.set(0);
    this.currentCursor.set(null);
    this.cursorStack.set([]);
  }

  private emitQuery(searchOverride?: string): void {
    this.queryChange.emit({
      page: this.page(),
      size: this.pageSize(),
      cursor: this.currentCursor(),
      search: searchOverride !== undefined ? searchOverride : this.searchText().trim(),
      sortField: this.sortField(),
      sortDirection: this.sortDirection(),
      filters: this.activeFilters(),
    });
  }

  private emitSelection(): void {
    this.selectionChange.emit({
      selectedIds: Array.from(this.selectedIds()),
      allFiltered: this.selectAllFiltered(),
    });
  }
}
