import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  HostListener,
  OnInit,
  computed,
  input,
  output,
  signal,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import { EnvironmentDto, KeyValuePair } from '../../../core/models/workspace.models';

@Component({
  selector: 'app-env-quick-drawer',
  standalone: true,
  imports: [CommonModule, FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div
      class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex justify-end"
      role="dialog"
      aria-modal="true"
      aria-labelledby="env-drawer-title"
      (click)="close.emit()"
    >
      <div
        class="w-full max-w-lg bg-surface-elevated border-l border-app h-full flex flex-col shadow-2xl"
        (click)="$event.stopPropagation()"
      >
        <!-- Header -->
        <div class="px-5 py-4 border-b border-app flex items-center justify-between gap-3 shrink-0">
          <div class="min-w-0">
            <h2 id="env-drawer-title" class="text-base font-bold text-main truncate">
              Environment Variables
            </h2>
            <p class="text-[11px] text-muted truncate">
              @if (environment(); as env) {
                Editing <span class="env-var-chip-resolved px-1.5 py-0.5 rounded font-mono">{{ env.name }}</span>
              } @else {
                Create an environment to store and resolve <code class="font-mono">{{ '{{variables}}' }}</code>
              }
            </p>
          </div>
          <button
            type="button"
            (click)="close.emit()"
            class="btn-secondary w-8 h-8 rounded-lg flex items-center justify-center text-xs cursor-pointer shrink-0"
            aria-label="Close environment variables panel"
          >
            ✕
          </button>
        </div>

        <!-- Body -->
        <div class="flex-1 overflow-y-auto p-5 space-y-4">
          <label class="block space-y-1">
            <span class="text-[10px] font-extrabold uppercase tracking-wider text-muted">Environment Name</span>
            <input
              type="text"
              [ngModel]="envName()"
              (ngModelChange)="envName.set($event)"
              [readonly]="!canEdit()"
              placeholder="e.g. Localhost, Staging, Production"
              class="input-aura w-full px-3.5 py-2 text-xs font-semibold"
            />
          </label>

          <label class="flex items-center gap-2 text-xs text-secondary cursor-pointer select-none">
            <input
              type="checkbox"
              class="w-4 h-4 rounded cursor-pointer"
              [ngModel]="isDefault()"
              (ngModelChange)="isDefault.set($event)"
              [disabled]="!canEdit()"
            />
            <span>Set as default environment for this project</span>
          </label>

          <div class="space-y-2.5 pt-2 border-t border-subtle">
            <div class="flex flex-wrap items-center justify-between gap-2">
              <div class="flex items-center gap-2">
                <span class="text-xs font-bold text-main">Variables</span>
                <span class="env-var-chip-resolved text-[10px] font-mono font-bold px-1.5 py-0.5 rounded-full" title="Active / Total variables">
                  {{ activeCount() }}/{{ filledCount() }}
                </span>
              </div>
              <div class="flex items-center gap-2">
                <input
                  type="search"
                  [ngModel]="filterQuery()"
                  (ngModelChange)="filterQuery.set($event)"
                  placeholder="Filter variables..."
                  class="input-aura px-2.5 py-1 text-[11px] w-36"
                />
                @if (canEdit()) {
                  <button
                    type="button"
                    (click)="addRow()"
                    class="text-xs font-semibold text-bhagwa hover:underline cursor-pointer shrink-0"
                  >
                    + Add Variable
                  </button>
                }
              </div>
            </div>

            <div class="space-y-2">
              @for (item of filteredRows(); track item.index) {
                <div
                  class="flex flex-wrap sm:flex-nowrap items-center gap-2 p-2 rounded-xl bg-subtle/60 border border-app transition-opacity"
                  [class.opacity-60]="!item.row.enabled"
                >
                  <input
                    type="checkbox"
                    [checked]="item.row.enabled"
                    (change)="toggleRowEnabled(item.index)"
                    [disabled]="!canEdit()"
                    class="w-4 h-4 rounded cursor-pointer shrink-0"
                    [title]="item.row.enabled ? 'Active — click to deactivate' : 'Inactive — click to activate'"
                    [attr.aria-label]="'Toggle variable ' + (item.row.key || item.index + 1) + ' active'"
                  />
                  <input
                    type="text"
                    [ngModel]="item.row.key"
                    (ngModelChange)="updateRow(item.index, $event, item.row.value)"
                    [readonly]="!canEdit()"
                    placeholder="Variable name (e.g. baseUrl)"
                    class="input-aura flex-1 min-w-[110px] px-2.5 py-1.5 text-xs font-mono font-semibold bg-surface"
                    [class.env-var-highlight-resolved]="item.row.enabled && item.row.key.trim().length > 0"
                    [class.line-through]="!item.row.enabled"
                  />
                  <input
                    type="text"
                    [ngModel]="item.row.value"
                    (ngModelChange)="updateRow(item.index, item.row.key, $event)"
                    [readonly]="!canEdit()"
                    placeholder="Value"
                    class="input-aura flex-1 min-w-[110px] px-2.5 py-1.5 text-xs font-mono bg-surface"
                  />
                  @if (!item.row.enabled) {
                    <span class="text-[9px] font-bold uppercase px-1.5 py-0.5 rounded bg-muted text-muted border border-app shrink-0">
                      Off
                    </span>
                  }
                  @if (canEdit()) {
                    <button
                      type="button"
                      (click)="removeRow(item.index)"
                      class="text-xs text-rose-600 dark:text-rose-400 hover:bg-rose-500/10 rounded-lg px-2 py-1 cursor-pointer shrink-0"
                      aria-label="Delete variable"
                    >
                      ✕
                    </button>
                  }
                </div>
              } @empty {
                <p class="text-xs text-muted text-center py-6">
                  No variables match "{{ filterQuery() }}".
                </p>
              }
            </div>
          </div>

          @if (unresolvedVariables().length > 0 && canEdit()) {
            <div class="p-3.5 rounded-xl bg-amber-500/10 border border-amber-500/25 space-y-2">
              <p class="text-[11px] font-bold text-amber-600 dark:text-amber-400">
                ⚠ Unresolved Variables in Active Request
              </p>
              <div class="flex flex-wrap gap-1.5">
                @for (name of unresolvedVariables(); track name) {
                  <button
                    type="button"
                    (click)="prefillMissing(name)"
                    class="px-2 py-0.5 text-[11px] font-mono rounded-md bg-surface border border-amber-500/30 text-amber-600 dark:text-amber-400 hover:bg-amber-500/10 cursor-pointer"
                  >
                    + {{ '{{' + name + '}}' }}
                  </button>
                }
              </div>
            </div>
          }
        </div>

        <!-- Footer -->
        <div class="px-5 py-3.5 border-t border-app bg-surface flex items-center justify-end gap-2 shrink-0">
          <button
            type="button"
            (click)="close.emit()"
            class="btn-secondary px-4 py-2 text-xs rounded-xl cursor-pointer"
          >
            {{ canEdit() ? 'Cancel' : 'Close' }}
          </button>
          @if (canEdit()) {
            <button
              type="button"
              [disabled]="!envName().trim()"
              (click)="save()"
              class="btn-bhagwa px-5 py-2 text-xs rounded-xl cursor-pointer"
            >
              {{ environment() ? 'Save Variables' : 'Create Environment' }}
            </button>
          }
        </div>
      </div>
    </div>
  `,
})
export class EnvQuickDrawerComponent implements OnInit {
  readonly environment = input<EnvironmentDto | null>(null);
  readonly canEdit = input<boolean>(false);
  readonly initialMissingVar = input<string | null>(null);
  readonly unresolvedVariables = input<string[]>([]);

  readonly close = output<void>();
  readonly saveEnv = output<{
    id: string | null;
    name: string;
    isDefault: boolean;
    variables: Record<string, string>;
    disabledVariables: string[];
  }>();

  readonly envName = signal<string>('');
  readonly isDefault = signal<boolean>(false);
  readonly rows = signal<KeyValuePair[]>([]);
  readonly filterQuery = signal<string>('');

  readonly filledCount = computed(
    () => this.rows().filter((r) => r.key.trim().length > 0).length,
  );

  readonly activeCount = computed(
    () => this.rows().filter((r) => r.enabled && r.key.trim().length > 0).length,
  );

  readonly filteredRows = computed(() => {
    const q = this.filterQuery().trim().toLowerCase();
    return this.rows()
      .map((row, index) => ({ row, index }))
      .filter(({ row }) =>
        !q || row.key.toLowerCase().includes(q) || row.value.toLowerCase().includes(q),
      );
  });

  ngOnInit(): void {
    const env = this.environment();
    if (env) {
      this.envName.set(env.name);
      this.isDefault.set(env.isDefault);
      const disabled = new Set(env.disabledVariables || []);
      const initial = Object.entries(env.variables || {}).map(([key, val]) => ({
        key,
        value: val != null ? String(val) : '',
        enabled: !disabled.has(key),
      }));
      this.rows.set(initial.length > 0 ? initial : [{ key: '', value: '', enabled: true }]);
    } else {
      this.envName.set('Default');
      this.isDefault.set(true);
      this.rows.set([{ key: 'baseUrl', value: 'http://localhost:8080', enabled: true }]);
    }

    const missing = this.initialMissingVar();
    if (missing) {
      this.prefillMissing(missing);
    }
  }

  @HostListener('window:keydown.escape')
  onEscape(): void {
    this.close.emit();
  }

  addRow(): void {
    this.rows.update((prev) => [...prev, { key: '', value: '', enabled: true }]);
  }

  updateRow(index: number, key: string, value: string): void {
    this.rows.update((prev) => prev.map((r, i) => (i === index ? { ...r, key, value } : r)));
  }

  toggleRowEnabled(index: number): void {
    this.rows.update((prev) => prev.map((r, i) => (i === index ? { ...r, enabled: !r.enabled } : r)));
  }

  removeRow(index: number): void {
    this.rows.update((prev) => prev.filter((_, i) => i !== index));
  }

  prefillMissing(name: string): void {
    const trimmed = name.trim();
    if (!trimmed) return;
    const existingIdx = this.rows().findIndex((r) => r.key.trim() === trimmed);
    if (existingIdx >= 0) {
      this.rows.update((prev) => prev.map((r, i) => (i === existingIdx ? { ...r, enabled: true } : r)));
    } else {
      this.rows.update((prev) => [
        ...prev.filter((r) => r.key.trim().length > 0 || r.value.trim().length > 0),
        { key: trimmed, value: '', enabled: true },
      ]);
    }
  }

  save(): void {
    const name = this.envName().trim();
    if (!name) return;
    const variables: Record<string, string> = {};
    const disabledVariables: string[] = [];
    for (const row of this.rows()) {
      const k = row.key.trim();
      if (k) {
        variables[k] = row.value;
        if (!row.enabled) {
          disabledVariables.push(k);
        }
      }
    }
    this.saveEnv.emit({
      id: this.environment()?.id ?? null,
      name,
      isDefault: this.isDefault(),
      variables,
      disabledVariables,
    });
  }
}
