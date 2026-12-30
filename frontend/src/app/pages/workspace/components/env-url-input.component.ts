import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  computed,
  input,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';

interface HighlightSegment {
  text: string;
  kind: 'plain' | 'resolved' | 'unresolved';
  resolvedValue?: string;
}

const ENV_VAR_TOKEN_REGEX = /(\{\{\s*[a-zA-Z0-9_.-]+\s*}})/g;
const ACTIVE_TRIGGER_REGEX = /\{\{\s*([a-zA-Z0-9_.-]*)$/;

@Component({
  selector: 'app-env-url-input',
  standalone: true,
  imports: [CommonModule, FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  host: {
    class: 'flex-1 min-w-0 block',
  },
  template: `
    <div class="relative w-full min-w-0">
      <!-- Real-time highlighted backdrop synced pixel-for-pixel with transparent foreground input -->
      <div
        #highlightLayer
        aria-hidden="true"
        class="pointer-events-none absolute inset-0 px-3.5 py-2.5 text-xs font-mono leading-[1.25rem] whitespace-pre overflow-hidden rounded-xl border border-transparent flex items-center"
      >
        @if (!value()) {
          <span class="text-muted truncate">{{ placeholder() }}</span>
        } @else {
          @for (seg of segments(); track $index) {
            @if (seg.kind === 'resolved') {
              <span class="env-var-highlight-resolved">{{ seg.text }}</span>
            } @else if (seg.kind === 'unresolved') {
              <span class="env-var-highlight-unresolved">{{ seg.text }}</span>
            } @else {
              <span class="text-main">{{ seg.text }}</span>
            }
          }
        }
      </div>

      <input
        #urlInput
        type="text"
        [value]="value()"
        (input)="onInput($event)"
        (scroll)="syncScroll()"
        (keydown)="onKeyDown($event)"
        (click)="updateAutocomplete()"
        (focus)="isFocused.set(true); updateAutocomplete()"
        (blur)="onBlur()"
        autocomplete="off"
        spellcheck="false"
        [attr.aria-label]="ariaLabel()"
        class="env-url-caret relative z-10 w-full px-3.5 py-2.5 text-xs font-mono leading-[1.25rem] bg-subtle/60 border border-app rounded-xl text-transparent selection:text-transparent focus:outline-none focus:border-bhagwa-600 focus:ring-2 focus:ring-bhagwa-500/25 transition-all"
      />

      <!-- Live {{variable}} Autocomplete Dropdown -->
      @if (showDropdown()) {
        <div
          role="listbox"
          aria-label="Environment variable suggestions"
          class="absolute left-0 right-0 mt-1.5 z-50 bg-surface-elevated border border-app rounded-xl shadow-2xl overflow-hidden max-h-64 overflow-y-auto"
        >
          <div class="px-3 py-1.5 border-b border-subtle flex items-center justify-between gap-2 text-[10px] font-bold uppercase tracking-wider text-muted">
            <span class="truncate">Environment Variables</span>
            @if (environmentName()) {
              <span class="env-var-chip-resolved px-1.5 py-0.5 rounded font-mono normal-case shrink-0">{{ environmentName() }}</span>
            } @else {
              <span class="shrink-0">No Active Env</span>
            }
          </div>

          @for (item of suggestions(); track item.key; let idx = $index) {
            <button
              type="button"
              role="option"
              [attr.aria-selected]="activeIndex() === idx"
              (mousedown)="applySuggestion(item.key, $event)"
              class="w-full px-3 py-2 text-left flex items-center justify-between gap-3 text-xs transition-colors cursor-pointer"
              [ngClass]="activeIndex() === idx ? 'bg-surface-hover' : 'hover:bg-surface-hover/70'"
            >
              <span class="env-var-chip-resolved px-1.5 py-0.5 rounded font-mono font-semibold shrink-0">
                {{ '{{' + item.key + '}}' }}
              </span>
              <span class="font-mono text-[11px] text-secondary truncate">{{ item.value }}</span>
            </button>
          }

          @if (showCreateOption()) {
            <button
              type="button"
              (mousedown)="triggerQuickCreate($event)"
              class="w-full px-3 py-2 text-left border-t border-subtle flex items-center justify-between gap-2 text-xs hover:bg-surface-hover transition-colors cursor-pointer"
            >
              <span class="text-amber-600 dark:text-amber-400 font-semibold truncate">
                + Add <span class="font-mono">{{ '{{' + triggerQuery() + '}}' }}</span> to environment
              </span>
              <span class="text-[10px] text-muted shrink-0">Enter value</span>
            </button>
          }

          @if (suggestions().length === 0 && !showCreateOption()) {
            <p class="px-3 py-2.5 text-xs text-muted">
              @if (envEntries().length === 0) {
                No variables in active environment yet. Keep typing a name to add one.
              } @else {
                No matching variables.
              }
            </p>
          }
        </div>
      }
    </div>
  `,
})
export class EnvUrlInputComponent {
  readonly value = input.required<string>();
  readonly variables = input<Record<string, unknown>>({});
  readonly environmentName = input<string | null>(null);
  readonly placeholder = input<string>('http://localhost:8080/api/v1/... or {{baseUrl}}/users');
  readonly ariaLabel = input<string>('Request URL');
  readonly canEditEnv = input<boolean>(false);

  readonly valueChange = output<string>();
  readonly submitEnter = output<void>();
  readonly quickAddVariable = output<string>();

  private readonly urlInputRef = viewChild<ElementRef<HTMLInputElement>>('urlInput');
  private readonly highlightLayerRef = viewChild<ElementRef<HTMLDivElement>>('highlightLayer');

  readonly isFocused = signal<boolean>(false);
  readonly triggerStart = signal<number | null>(null);
  readonly triggerQuery = signal<string>('');
  readonly activeIndex = signal<number>(0);

  readonly envEntries = computed(() =>
    Object.entries(this.variables() || {}).map(([key, val]) => ({
      key,
      value: val != null ? String(val) : '',
    })),
  );

  readonly segments = computed<HighlightSegment[]>(() => {
    const text = this.value();
    const vars = this.variables() || {};
    if (!text) return [];
    const parts = text.split(ENV_VAR_TOKEN_REGEX);
    return parts
      .filter((p) => p.length > 0)
      .map((part) => {
        const match = part.match(/^\{\{\s*([a-zA-Z0-9_.-]+)\s*}}$/);
        if (!match) {
          return { text: part, kind: 'plain' as const };
        }
        const name = match[1];
        const hasKey = Object.prototype.hasOwnProperty.call(vars, name) && vars[name] != null;
        return hasKey
          ? { text: part, kind: 'resolved' as const, resolvedValue: String(vars[name]) }
          : { text: part, kind: 'unresolved' as const };
      });
  });

  readonly suggestions = computed(() => {
    const q = this.triggerQuery().trim().toLowerCase();
    const all = this.envEntries();
    if (!q) return all;
    return all.filter((entry) => entry.key.toLowerCase().includes(q));
  });

  readonly showCreateOption = computed(() => {
    if (!this.canEditEnv()) return false;
    const q = this.triggerQuery().trim();
    if (!q) return false;
    return !this.envEntries().some((e) => e.key.toLowerCase() === q.toLowerCase());
  });

  readonly showDropdown = computed(() => this.isFocused() && this.triggerStart() !== null);

  onInput(event: Event): void {
    const target = event.target as HTMLInputElement;
    this.valueChange.emit(target.value);
    this.updateAutocomplete(target);
    this.syncScroll();
  }

  syncScroll(): void {
    const inputEl = this.urlInputRef()?.nativeElement;
    const layerEl = this.highlightLayerRef()?.nativeElement;
    if (inputEl && layerEl) {
      layerEl.scrollLeft = inputEl.scrollLeft;
    }
  }

  updateAutocomplete(el?: HTMLInputElement): void {
    const inputEl = el ?? this.urlInputRef()?.nativeElement;
    if (!inputEl) return;
    const cursor = inputEl.selectionStart ?? inputEl.value.length;
    const beforeCursor = inputEl.value.slice(0, cursor);
    const match = beforeCursor.match(ACTIVE_TRIGGER_REGEX);
    if (match) {
      const startIdx = beforeCursor.lastIndexOf('{{');
      this.triggerStart.set(startIdx);
      this.triggerQuery.set(match[1] ?? '');
      this.activeIndex.set(0);
    } else {
      this.triggerStart.set(null);
      this.triggerQuery.set('');
    }
  }

  onKeyDown(event: KeyboardEvent): void {
    if (this.showDropdown()) {
      const items = this.suggestions();
      if (event.key === 'ArrowDown') {
        event.preventDefault();
        if (items.length > 0) {
          this.activeIndex.update((i) => (i + 1) % items.length);
        }
        return;
      }
      if (event.key === 'ArrowUp') {
        event.preventDefault();
        if (items.length > 0) {
          this.activeIndex.update((i) => (i - 1 + items.length) % items.length);
        }
        return;
      }
      if ((event.key === 'Enter' || event.key === 'Tab') && items.length > 0) {
        event.preventDefault();
        const chosen = items[this.activeIndex()] ?? items[0];
        this.applySuggestion(chosen.key);
        return;
      }
      if (event.key === 'Escape') {
        event.preventDefault();
        event.stopPropagation();
        this.triggerStart.set(null);
        return;
      }
    }

    if (event.key === 'Enter') {
      this.submitEnter.emit();
    }
  }

  onBlur(): void {
    // Allow mousedown on dropdown items to complete before closing.
    setTimeout(() => {
      this.isFocused.set(false);
      this.triggerStart.set(null);
    }, 120);
  }

  applySuggestion(varKey: string, event?: MouseEvent): void {
    event?.preventDefault();
    const inputEl = this.urlInputRef()?.nativeElement;
    const current = this.value();
    const start = this.triggerStart();
    if (!inputEl || start === null) return;

    const cursor = inputEl.selectionStart ?? current.length;
    const rest = current.slice(cursor);
    const hasClosing = rest.startsWith('}}');
    const insertion = `{{${varKey}}}`;
    const nextValue = current.slice(0, start) + insertion + (hasClosing ? rest.slice(2) : rest);
    const nextCursor = start + insertion.length;

    this.valueChange.emit(nextValue);
    this.triggerStart.set(null);
    this.triggerQuery.set('');

    setTimeout(() => {
      inputEl.focus();
      inputEl.setSelectionRange(nextCursor, nextCursor);
      this.syncScroll();
    }, 0);
  }

  triggerQuickCreate(event: MouseEvent): void {
    event.preventDefault();
    const name = this.triggerQuery().trim();
    this.triggerStart.set(null);
    this.isFocused.set(false);
    if (name) {
      this.quickAddVariable.emit(name);
    }
  }
}
