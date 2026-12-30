import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';

/**
 * Reusable empty-state panel matching ApiAura's sovereign card system.
 */
@Component({
  selector: 'app-empty-state',
  standalone: true,
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="bg-surface border border-dashed border-app rounded-2xl p-8 sm:p-10 text-center space-y-3">
      @if (icon()) {
        <div class="w-11 h-11 mx-auto rounded-2xl bg-bhagwa-500/10 border border-bhagwa-500/25 text-bhagwa flex items-center justify-center text-lg font-bold">
          {{ icon() }}
        </div>
      }
      <div class="space-y-1 max-w-md mx-auto">
        <h3 class="text-sm font-bold text-main">{{ title() }}</h3>
        <p class="text-xs text-muted leading-relaxed">{{ message() }}</p>
      </div>
      @if (actionLabel()) {
        @if (actionRoute()) {
          <a [routerLink]="actionRoute()" class="btn-bhagwa inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs mt-1">
            {{ actionLabel() }}
          </a>
        } @else {
          <button type="button" (click)="actionClick.emit()" class="btn-bhagwa inline-flex items-center gap-1.5 px-4 py-2 rounded-xl text-xs mt-1 cursor-pointer">
            {{ actionLabel() }}
          </button>
        }
      }
    </div>
  `,
})
export class EmptyStateComponent {
  readonly icon = input<string>('✦');
  readonly title = input.required<string>();
  readonly message = input.required<string>();
  readonly actionLabel = input<string>('');
  readonly actionRoute = input<string | null>(null);
  readonly actionClick = output<void>();
}
