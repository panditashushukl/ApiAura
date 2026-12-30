import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, HostListener, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

@Component({
  selector: 'app-collection-import-modal',
  standalone: true,
  imports: [CommonModule, FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div
      class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="wb-import-modal-title"
      (click)="close.emit()"
    >
      <div
        class="w-full max-w-lg bg-surface-elevated border border-app rounded-2xl p-6 space-y-4 shadow-2xl max-h-[85vh] overflow-y-auto"
        (click)="$event.stopPropagation()"
      >
        <div class="flex items-center justify-between border-b border-subtle pb-3">
          <div>
            <h2 id="wb-import-modal-title" class="text-base font-bold text-main">
              Import Collection
            </h2>
            <p class="text-[11px] text-muted">
              Import into <strong class="text-main">{{ projectName() || 'Active Project' }}</strong>
            </p>
          </div>
          <button
            type="button"
            (click)="close.emit()"
            class="btn-secondary w-8 h-8 rounded-lg flex items-center justify-center text-xs cursor-pointer"
            aria-label="Close import modal"
          >
            ✕
          </button>
        </div>

        <div class="flex flex-wrap items-center justify-between gap-2">
          <select
            [ngModel]="format()"
            (ngModelChange)="format.set($event)"
            aria-label="Import format"
            class="input-aura px-3 py-1.5 text-xs font-semibold"
          >
            <option value="POSTMAN">Postman v2.1 JSON</option>
            <option value="OPENAPI">OpenAPI 3.0 JSON</option>
          </select>

          <label class="btn-secondary px-3 py-1.5 text-xs rounded-lg cursor-pointer inline-flex items-center gap-1.5">
            <svg class="w-3.5 h-3.5" fill="none" viewBox="0 0 24 24" stroke="currentColor" stroke-width="2">
              <path stroke-linecap="round" stroke-linejoin="round" d="M4 16v1a3 3 0 003 3h10a3 3 0 003-3v-1m-4-8l-4-4m0 0L8 8m4-4v12" />
            </svg>
            <span>Choose .json File</span>
            <input type="file" accept=".json,application/json" (change)="onFileSelected($event)" class="hidden" />
          </label>
        </div>

        @if (fileError()) {
          <p class="text-xs text-rose-600 dark:text-rose-400 font-semibold">✕ {{ fileError() }}</p>
        }

        <textarea
          [ngModel]="content()"
          (ngModelChange)="content.set($event)"
          rows="8"
          placeholder="Paste Postman Collection v2.1 or OpenAPI 3.0 JSON here..."
          class="input-aura w-full p-3 text-xs font-mono"
        ></textarea>

        <div class="flex justify-end gap-2">
          <button
            type="button"
            (click)="close.emit()"
            class="btn-secondary px-4 py-2 text-xs rounded-xl cursor-pointer"
          >
            Cancel
          </button>
          <button
            type="button"
            [disabled]="!content().trim()"
            (click)="submit()"
            class="btn-bhagwa px-4 py-2 text-xs rounded-xl cursor-pointer"
          >
            Import into Project
          </button>
        </div>
      </div>
    </div>
  `,
})
export class CollectionImportModalComponent {
  readonly projectName = input<string | null>(null);

  readonly close = output<void>();
  readonly importSubmit = output<{ format: 'POSTMAN' | 'OPENAPI'; content: string }>();

  readonly format = signal<'POSTMAN' | 'OPENAPI'>('POSTMAN');
  readonly content = signal<string>('');
  readonly fileError = signal<string | null>(null);

  @HostListener('window:keydown.escape')
  onEscape(): void {
    this.close.emit();
  }

  onFileSelected(event: Event): void {
    const file = (event.target as HTMLInputElement).files?.[0];
    if (!file) return;
    if (file.size > 5 * 1024 * 1024) {
      this.fileError.set('File is too large (max 5 MB).');
      return;
    }
    this.fileError.set(null);
    const reader = new FileReader();
    reader.onload = () => {
      const text = typeof reader.result === 'string' ? reader.result : '';
      this.content.set(text);
    };
    reader.onerror = () => this.fileError.set('Failed to read selected file.');
    reader.readAsText(file);
  }

  submit(): void {
    const trimmed = this.content().trim();
    if (!trimmed) return;
    this.importSubmit.emit({ format: this.format(), content: trimmed });
  }
}
