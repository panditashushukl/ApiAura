import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';

/**
 * Consistent feedback banner separating Success (✓), Error (✕), and Warning (⚠) semantics.
 */
@Component({
  selector: 'app-status-banner',
  standalone: true,
  imports: [CommonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (errorMessage() || successMessage() || warningMessage()) {
      <div
        role="status"
        class="px-4 sm:px-6 py-2.5 border-b border-app text-xs font-semibold flex items-center justify-between gap-3 shrink-0"
        [ngClass]="
          errorMessage()
            ? 'bg-rose-500/10 text-rose-600 dark:text-rose-400'
            : warningMessage()
              ? 'bg-amber-500/10 text-amber-600 dark:text-amber-400'
              : 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400'
        "
      >
        <span class="min-w-0 break-words">
          @if (errorMessage()) {
            ✕ {{ errorMessage() }}
          } @else if (warningMessage()) {
            ⚠ {{ warningMessage() }}
          } @else {
            ✓ {{ successMessage() }}
          }
        </span>
        <button
          type="button"
          (click)="dismiss.emit()"
          class="text-[11px] opacity-80 hover:opacity-100 underline shrink-0 cursor-pointer"
        >
          Dismiss
        </button>
      </div>
    }
  `,
})
export class StatusBannerComponent {
  readonly successMessage = input<string | null>(null);
  readonly errorMessage = input<string | null>(null);
  readonly warningMessage = input<string | null>(null);
  readonly dismiss = output<void>();
}
