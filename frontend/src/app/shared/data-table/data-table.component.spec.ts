import { ComponentFixture, TestBed } from '@angular/core/testing';
import { DataTableComponent } from './data-table.component';
import { DataTableColumn, DataTableConfig, DataTableQuery } from './data-table.models';

interface RowItem {
  id: string;
  name: string;
  status: string;
}

describe('DataTableComponent', () => {
  let fixture: ComponentFixture<DataTableComponent<RowItem>>;
  let component: DataTableComponent<RowItem>;

  const config: DataTableConfig = {
    id: 'test-table',
    searchPlaceholder: 'Find item...',
    paginationMode: 'cursor',
    defaultPageSize: 10,
    defaultSortField: 'name',
    defaultSortDirection: 'asc',
    selectionMode: 'multiple',
  };

  const columns: DataTableColumn<RowItem>[] = [
    { key: 'name', label: 'Name', sortable: true },
    { key: 'status', label: 'Status' },
  ];

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [DataTableComponent],
    }).compileComponents();

    fixture = TestBed.createComponent(DataTableComponent<RowItem>);
    component = fixture.componentInstance;
    fixture.componentRef.setInput('config', config);
    fixture.componentRef.setInput('columns', columns);
    fixture.componentRef.setInput('pageData', {
      content: [
        { id: '1', name: 'Alpha', status: 'ACTIVE' },
        { id: '2', name: 'Beta', status: 'INACTIVE' },
      ],
      page: 0,
      size: 10,
      totalElements: 25,
      hasPrev: false,
      hasNext: true,
      nextCursor: 'cursor-page-2',
    });
    fixture.detectChanges();
  });

  it('renders rows and emits sort and cursor pagination queries', () => {
    const emitted: DataTableQuery[] = [];
    component.queryChange.subscribe((q) => emitted.push(q));

    expect(fixture.nativeElement.textContent).toContain('Alpha');
    expect(fixture.nativeElement.textContent).toContain('Beta');

    component.onSort(columns[0]);
    expect(emitted.at(-1)?.sortDirection).toBe('desc');
    expect(emitted.at(-1)?.cursor).toBeNull();

    component.goToNextPage();
    expect(emitted.at(-1)?.cursor).toBe('cursor-page-2');
    expect(emitted.at(-1)?.page).toBe(1);

    component.goToPrevPage();
    expect(emitted.at(-1)?.cursor).toBeNull();
    expect(emitted.at(-1)?.page).toBe(0);
  });

  it('supports debounced search emission', () => {
    vi.useFakeTimers();
    try {
      const emitted: DataTableQuery[] = [];
      component.queryChange.subscribe((q) => emitted.push(q));

      component.onSearchInput('Al');
      component.onSearchInput('Alpha');
      expect(emitted.length).toBe(0);

      vi.advanceTimersByTime(350);
      expect(emitted.length).toBe(1);
      expect(emitted[0].search).toBe('Alpha');
    } finally {
      vi.useRealTimers();
    }
  });

  it('supports bounded row selection, select-all-filtered, column toggle, and reorder', () => {
    const selections: { selectedIds: string[]; allFiltered: boolean }[] = [];
    component.selectionChange.subscribe((s) => selections.push(s));

    component.toggleSelectAllPage();
    expect(selections.at(-1)).toEqual({ selectedIds: ['1', '2'], allFiltered: false });

    component.enableSelectAllFiltered();
    expect(selections.at(-1)?.allFiltered).toBe(true);

    component.toggleColumnVisibility('status');
    expect(component.visibleColumns().map((c) => c.key)).toEqual(['name']);

    component.moveColumn('status', -1);
    expect(component.orderedColumns().map((c) => c.key)).toEqual(['status', 'name']);
  });

  it('displays error banner and emits retry', () => {
    let retried = false;
    component.retry.subscribe(() => (retried = true));
    fixture.componentRef.setInput('errorMessage', 'Backend unreachable');
    fixture.detectChanges();

    expect(fixture.nativeElement.textContent).toContain('Backend unreachable');
    const retryBtn = Array.from(fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>).find(
      (b) => b.textContent?.trim() === 'Retry',
    );
    retryBtn?.click();
    expect(retried).toBe(true);
  });
});
