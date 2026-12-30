import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { RouterLink } from '@angular/router';

export interface BreadcrumbItem {
  label: string;
  route?: string;
}

/**
 * Standardized Level-3 Contextual SubHeader conforming to `agents/topbarNavBarSidebar.md`.
 */
@Component({
  selector: 'app-page-header',
  standalone: true,
  imports: [CommonModule, RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="px-4 sm:px-6 py-4 bg-surface border-b border-app flex flex-col md:flex-row md:items-center justify-between gap-3 shrink-0">
      <div class="flex items-start sm:items-center gap-3 min-w-0">
        @if (icon()) {
          <div class="w-10 h-10 rounded-2xl bg-bhagwa-500/10 text-bhagwa border border-bhagwa-500/25 flex items-center justify-center text-base font-bold shrink-0">
            {{ icon() }}
          </div>
        }
        <div class="min-w-0 space-y-0.5">
          @if (breadcrumbs().length > 0) {
            <nav aria-label="Breadcrumb" class="flex flex-wrap items-center gap-1.5 text-[11px] font-medium text-muted">
              @for (crumb of breadcrumbs(); track crumb.label; let last = $last) {
                @if (crumb.route && !last) {
                  <a [routerLink]="crumb.route" class="hover:text-bhagwa transition-colors">{{ crumb.label }}</a>
                } @else {
                  <span [class.text-main]="last" [class.font-bold]="last">{{ crumb.label }}</span>
                }
                @if (!last) {
                  <span aria-hidden="true">/</span>
                }
              }
            </nav>
          }
          <div class="flex flex-wrap items-center gap-2">
            <h1 class="text-lg sm:text-xl font-extrabold tracking-tight text-main truncate">{{ title() }}</h1>
            @if (badge()) {
              <span class="text-[10px] font-bold uppercase tracking-wider px-2 py-0.5 rounded-full bg-bhagwa-500/10 text-bhagwa border border-bhagwa-500/25 shrink-0">
                {{ badge() }}
              </span>
            }
          </div>
          @if (subtitle()) {
            <p class="text-xs text-secondary">{{ subtitle() }}</p>
          }
        </div>
      </div>

      <div class="flex flex-wrap items-center gap-2 shrink-0">
        <ng-content></ng-content>
      </div>
    </div>
  `,
})
export class PageHeaderComponent {
  readonly title = input.required<string>();
  readonly subtitle = input<string>('');
  readonly icon = input<string>('');
  readonly badge = input<string | null>(null);
  readonly breadcrumbs = input<BreadcrumbItem[]>([]);
}
