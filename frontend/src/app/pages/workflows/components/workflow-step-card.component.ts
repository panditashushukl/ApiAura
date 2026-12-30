import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, input, output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { methodBadgeClass } from '../../../shared/ui/http-badges.util';
import { EditableWorkflowStep } from './workflow-step.model';

@Component({
  selector: 'app-workflow-step-card',
  standalone: true,
  imports: [CommonModule, FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="border border-app rounded-xl bg-subtle/50 overflow-hidden transition-colors hover:border-bhagwa-500/30">
      <div class="px-4 py-3 flex flex-wrap items-center justify-between gap-3">
        <div class="flex items-center gap-3 min-w-0 flex-1">
          <span class="w-6 h-6 rounded-full bg-bhagwa-500/15 text-bhagwa border border-bhagwa-500/25 text-[11px] font-bold flex items-center justify-center shrink-0">
            {{ index() + 1 }}
          </span>
          @if (canEdit()) {
            <input
              type="checkbox"
              [ngModel]="step().enabled"
              (ngModelChange)="patchStep({ enabled: $event })"
              class="w-4 h-4 rounded cursor-pointer shrink-0"
              title="Enable or disable step"
              [attr.aria-label]="'Enable step ' + (index() + 1)"
            />
          }
          <span
            class="text-[10px] font-bold px-2 py-0.5 rounded border shrink-0"
            [ngClass]="methodClass(step().apiMethod)"
          >
            {{ step().apiMethod }}
          </span>
          <div class="min-w-0 flex-1">
            <div class="flex items-center gap-2 min-w-0">
              <p class="text-xs font-bold text-main truncate" [class.opacity-50]="!step().enabled">
                {{ step().apiName }}
              </p>
              @if (step().expectedStatus) {
                <span class="hidden sm:inline text-[10px] font-mono px-1.5 py-0.5 rounded bg-surface border border-subtle text-muted shrink-0">
                  expect {{ step().expectedStatus }}
                </span>
              }
              @if (step().delayMs > 0) {
                <span class="hidden sm:inline text-[10px] font-mono px-1.5 py-0.5 rounded bg-surface border border-subtle text-muted shrink-0">
                  +{{ step().delayMs }}ms
                </span>
              }
              @if (step().extractPairs.length > 0) {
                <span class="hidden sm:inline text-[10px] font-mono px-1.5 py-0.5 rounded bg-bhagwa-500/10 border border-bhagwa-500/25 text-bhagwa shrink-0">
                  {{ step().extractPairs.length }} var{{ step().extractPairs.length === 1 ? '' : 's' }}
                </span>
              }
            </div>
            <p class="text-[11px] font-mono text-muted truncate">{{ step().apiUrl }}</p>
          </div>
        </div>

        <div class="flex items-center gap-1.5 shrink-0">
          <button
            type="button"
            (click)="patchStep({ expanded: !step().expanded })"
            class="btn-secondary px-2.5 py-1 text-[11px] rounded-lg cursor-pointer"
          >
            {{ step().expanded ? 'Hide Config' : 'Configure' }}
          </button>
          @if (canEdit()) {
            <button
              type="button"
              [disabled]="index() === 0"
              (click)="moveUp.emit()"
              class="btn-secondary px-2 py-1 text-xs rounded-lg cursor-pointer"
              title="Move Up"
              aria-label="Move step up"
            >
              ↑
            </button>
            <button
              type="button"
              [disabled]="index() === totalSteps() - 1"
              (click)="moveDown.emit()"
              class="btn-secondary px-2 py-1 text-xs rounded-lg cursor-pointer"
              title="Move Down"
              aria-label="Move step down"
            >
              ↓
            </button>
            <button
              type="button"
              (click)="duplicate.emit()"
              class="btn-secondary px-2 py-1 text-[11px] rounded-lg cursor-pointer"
              title="Duplicate Step"
              aria-label="Duplicate step"
            >
              ⧉
            </button>
            <button
              type="button"
              (click)="remove.emit()"
              class="px-2 py-1 text-xs bg-rose-500/10 hover:bg-rose-500/20 border border-rose-500/25 rounded-lg text-rose-600 dark:text-rose-400 cursor-pointer transition-colors"
              title="Remove Step"
              aria-label="Remove step"
            >
              ✕
            </button>
          }
        </div>
      </div>

      @if (step().expanded) {
        <div class="px-4 py-4 border-t border-app bg-surface space-y-4 text-xs">
          <div class="grid grid-cols-1 sm:grid-cols-3 gap-3">
            <label class="space-y-1">
              <span class="text-[11px] font-semibold text-secondary">Expected HTTP Status</span>
              <input
                type="number"
                [ngModel]="step().expectedStatus"
                (ngModelChange)="patchStep({ expectedStatus: $event === '' || $event === null ? null : +$event })"
                [readonly]="!canEdit()"
                placeholder="200"
                class="input-aura w-full px-3 py-1.5 text-xs"
              />
            </label>
            <label class="space-y-1">
              <span class="text-[11px] font-semibold text-secondary">Delay Before Step (ms)</span>
              <input
                type="number"
                [ngModel]="step().delayMs"
                (ngModelChange)="patchStep({ delayMs: clampDelay($event) })"
                [readonly]="!canEdit()"
                min="0"
                max="10000"
                class="input-aura w-full px-3 py-1.5 text-xs"
              />
            </label>
            <label class="flex items-center gap-2 sm:pt-5 text-secondary cursor-pointer select-none">
              <input
                type="checkbox"
                class="w-4 h-4 rounded cursor-pointer"
                [ngModel]="step().continueOnError"
                (ngModelChange)="patchStep({ continueOnError: $event })"
                [disabled]="!canEdit()"
              />
              <span>Continue workflow if this step fails</span>
            </label>
          </div>

          <div class="space-y-2">
            <div class="flex items-center justify-between gap-2">
              <span class="text-[11px] font-semibold text-secondary">Extract JSON Variables from Response</span>
              @if (canEdit()) {
                <button
                  type="button"
                  (click)="addExtractPair()"
                  class="text-[11px] font-semibold text-bhagwa hover:underline cursor-pointer"
                >
                  + Add Extraction
                </button>
              }
            </div>
            @for (pair of step().extractPairs; track $index) {
              <div class="flex flex-col sm:flex-row sm:items-center gap-2">
                <input
                  type="text"
                  [ngModel]="pair.key"
                  (ngModelChange)="updateExtractPair($index, $event, pair.value)"
                  [readonly]="!canEdit()"
                  placeholder="Variable name (e.g. token)"
                  class="input-aura flex-1 px-3 py-1.5 text-xs font-mono"
                />
                <span class="hidden sm:inline text-muted">←</span>
                <input
                  type="text"
                  [ngModel]="pair.value"
                  (ngModelChange)="updateExtractPair($index, pair.key, $event)"
                  [readonly]="!canEdit()"
                  placeholder="JSON path (e.g. data.accessToken)"
                  class="input-aura flex-1 px-3 py-1.5 text-xs font-mono"
                />
                @if (canEdit()) {
                  <button
                    type="button"
                    (click)="removeExtractPair($index)"
                    class="self-end sm:self-auto px-2 py-1 text-rose-600 dark:text-rose-400 hover:bg-rose-500/10 rounded-lg cursor-pointer"
                    aria-label="Remove variable extraction"
                  >
                    ✕
                  </button>
                }
              </div>
            } @empty {
              <p class="text-[11px] text-muted">No variable extractions configured for this step.</p>
            }
          </div>

          <label class="block space-y-1">
            <span class="text-[11px] font-semibold text-secondary">Body Override (optional)</span>
            <textarea
              [ngModel]="step().bodyOverride"
              (ngModelChange)="patchStep({ bodyOverride: $event })"
              [readonly]="!canEdit()"
              rows="3"
              [placeholder]="'Optional JSON payload override, supports {{variable}}'"
              class="input-aura w-full p-2.5 font-mono text-xs"
            ></textarea>
          </label>
        </div>
      }
    </div>
  `,
})
export class WorkflowStepCardComponent {
  readonly step = input.required<EditableWorkflowStep>();
  readonly index = input.required<number>();
  readonly totalSteps = input.required<number>();
  readonly canEdit = input<boolean>(false);

  readonly stepChange = output<EditableWorkflowStep>();
  readonly moveUp = output<void>();
  readonly moveDown = output<void>();
  readonly duplicate = output<void>();
  readonly remove = output<void>();

  readonly methodClass = methodBadgeClass;

  clampDelay(val: unknown): number {
    const n = Number(val);
    if (!Number.isFinite(n) || n < 0) return 0;
    return Math.min(10000, Math.round(n));
  }

  patchStep(patch: Partial<EditableWorkflowStep>): void {
    this.stepChange.emit({ ...this.step(), ...patch });
  }

  addExtractPair(): void {
    this.patchStep({
      extractPairs: [...this.step().extractPairs, { key: '', value: '', enabled: true }],
    });
  }

  updateExtractPair(idx: number, key: string, value: string): void {
    const updated = this.step().extractPairs.map((pair, i) =>
      i === idx ? { ...pair, key, value } : pair,
    );
    this.patchStep({ extractPairs: updated });
  }

  removeExtractPair(idx: number): void {
    this.patchStep({
      extractPairs: this.step().extractPairs.filter((_, i) => i !== idx),
    });
  }
}
