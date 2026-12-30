import { TemplateRef } from '@angular/core';

export type DataTableSortDirection = 'asc' | 'desc';
export type DataTablePaginationMode = 'offset' | 'cursor';
export type DataTableSelectionMode = 'none' | 'single' | 'multiple';

export interface DataTableColumn<T> {
  key: string;
  label: string;
  sortable?: boolean;
  sortField?: string;
  visible?: boolean;
  align?: 'left' | 'center' | 'right';
  width?: string;
  hideOnMobile?: boolean;
  /** Optional custom formatter when no template is registered. */
  format?: (row: T) => string;
  /** Optional cell template key bound via `cellTemplates`. */
  templateKey?: string;
}

export interface DataTableFilterOption {
  label: string;
  value: string;
}

export interface DataTableFilterDef {
  key: string;
  label: string;
  allLabel?: string;
  options: DataTableFilterOption[];
}

export interface DataTableAction<T> {
  id: string;
  label: string;
  variant?: 'default' | 'primary' | 'danger';
  visible?: (row: T) => boolean;
  disabled?: (row: T) => boolean;
}

export interface DataTableQuery {
  page: number;
  size: number;
  cursor: string | null;
  search: string;
  sortField: string;
  sortDirection: DataTableSortDirection;
  filters: Record<string, string>;
}

export interface DataTablePage<T> {
  content: T[];
  page: number;
  size: number;
  totalElements?: number | null;
  totalPages?: number | null;
  hasNext: boolean;
  hasPrev: boolean;
  nextCursor?: string | null;
}

export interface DataTableConfig {
  id: string;
  searchPlaceholder?: string;
  paginationMode?: DataTablePaginationMode;
  pageSizeOptions?: number[];
  defaultPageSize?: number;
  defaultSortField?: string;
  defaultSortDirection?: DataTableSortDirection;
  selectionMode?: DataTableSelectionMode;
  allowColumnToggle?: boolean;
  allowColumnReorder?: boolean;
  emptyTitle?: string;
  emptyMessage?: string;
  rowClickable?: boolean;
}

export interface DataTableCellContext<T> {
  $implicit: T;
  row: T;
  column: DataTableColumn<T>;
}

export type DataTableTemplateMap<T> = Record<string, TemplateRef<DataTableCellContext<T>>>;
