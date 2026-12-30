import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, HostListener, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { WorkflowMonitorDto } from '../../../core/models/workspace.models';

@Component({
  selector: 'app-workflow-monitors-modal',
  standalone: true,
  imports: [CommonModule, FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div
      class="fixed inset-0 z-50 bg-black/50 backdrop-blur-xs flex items-center justify-center p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="monitors-modal-title"
      (click)="close.emit()"
    >
      <div
        class="w-full max-w-xl bg-surface-elevated border border-app rounded-2xl p-5 sm:p-6 space-y-4 shadow-2xl max-h-[85vh] overflow-y-auto"
        (click)="$event.stopPropagation()"
      >
        <div class="flex items-center justify-between border-b border-subtle pb-3">
          <div>
            <h2 id="monitors-modal-title" class="text-base font-bold text-main">Scheduled Workflow Monitors</h2>
            <p class="text-[11px] text-muted">Run workflows on a Spring cron schedule with optional failure alerts.</p>
          </div>
          <button
            type="button"
            (click)="close.emit()"
            class="btn-secondary w-8 h-8 rounded-lg flex items-center justify-center text-xs cursor-pointer"
            aria-label="Close monitors dialog"
          >
            ✕
          </button>
        </div>

        @if (canEdit() && selectedWorkflowId()) {
          <div class="p-4 rounded-xl bg-subtle border border-app space-y-3">
            <p class="text-xs font-bold text-main">
              Schedule Selected Workflow <span class="text-bhagwa">({{ workflowName() }})</span>
            </p>
            <div class="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
              <input
                type="text"
                [ngModel]="monitorName()"
                (ngModelChange)="monitorName.set($event)"
                placeholder="Monitor Name"
                class="input-aura px-3 py-2 text-xs bg-surface"
              />
              <input
                type="text"
                [ngModel]="monitorCron()"
                (ngModelChange)="monitorCron.set($event)"
                placeholder="0 */5 * * * *"
                class="input-aura px-3 py-2 text-xs font-mono bg-surface"
              />
            </div>
            <div class="flex flex-col sm:flex-row sm:items-center gap-2.5">
              <input
                type="email"
                [ngModel]="monitorEmail()"
                (ngModelChange)="monitorEmail.set($event)"
                placeholder="Alert Email on Failure (optional)"
                class="input-aura flex-1 px-3 py-2 text-xs bg-surface"
              />
              <button
                type="button"
                [disabled]="!monitorName().trim() || !monitorCron().trim()"
                (click)="submit()"
                class="btn-bhagwa px-4 py-2 text-xs rounded-xl cursor-pointer shrink-0"
              >
                Schedule
              </button>
            </div>
          </div>
        }

        <div class="space-y-2">
          @for (m of monitors(); track m.id) {
            <div class="p-3.5 rounded-xl bg-subtle border border-app text-xs flex flex-wrap items-center justify-between gap-3">
              <div class="space-y-0.5 min-w-0 flex-1">
                <div class="flex flex-wrap items-center gap-2">
                  <span class="font-bold text-main">{{ m.name }}</span>
                  <span class="font-mono text-[10px] px-1.5 py-0.5 rounded bg-surface border border-app text-secondary">
                    {{ m.cronExpression }}
                  </span>
                  @if (m.lastStatus) {
                    <span
                      class="text-[10px] font-bold px-1.5 py-0.5 rounded border"
                      [ngClass]="
                        m.lastStatus === 'PASSED'
                          ? 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/20'
                          : 'bg-rose-500/10 text-rose-600 dark:text-rose-400 border-rose-500/20'
                      "
                    >
                      {{ m.lastStatus }}
                    </span>
                  }
                </div>
                <p class="text-[11px] text-muted truncate">
                  Workflow: {{ m.workflowName }}{{ m.lastSummary ? ' • ' + m.lastSummary : '' }}
                </p>
              </div>
              @if (canEdit()) {
                <div class="flex items-center gap-2.5 shrink-0">
                  <label class="flex items-center gap-1.5 text-[11px] text-secondary cursor-pointer">
                    <input
                      type="checkbox"
                      class="w-4 h-4 rounded cursor-pointer"
                      [checked]="m.enabled"
                      (change)="toggle.emit(m)"
                    />
                    <span>{{ m.enabled ? 'On' : 'Off' }}</span>
                  </label>
                  <button
                    type="button"
                    (click)="delete.emit(m.id)"
                    class="px-2.5 py-1 text-[11px] font-semibold bg-rose-500/10 border border-rose-500/25 rounded-lg text-rose-600 dark:text-rose-400 hover:bg-rose-500/20 cursor-pointer"
                  >
                    Delete
                  </button>
                </div>
              }
            </div>
          } @empty {
            <p class="text-xs text-muted text-center py-6">No scheduled monitors yet for this project.</p>
          }
        </div>
      </div>
    </div>
  `,
})
export class WorkflowMonitorsModalComponent {
  readonly monitors = input.required<WorkflowMonitorDto[]>();
  readonly selectedWorkflowId = input<string | null>(null);
  readonly workflowName = input<string>('');
  readonly canEdit = input<boolean>(false);

  readonly close = output<void>();
  readonly create = output<{ name: string; cronExpression: string; alertEmail?: string }>();
  readonly toggle = output<WorkflowMonitorDto>();
  readonly delete = output<string>();

  readonly monitorName = signal<string>('Health Check Monitor');
  readonly monitorCron = signal<string>('0 */5 * * * *');
  readonly monitorEmail = signal<string>('');

  @HostListener('window:keydown.escape')
  onEscape(): void {
    this.close.emit();
  }

  submit(): void {
    const name = this.monitorName().trim();
    const cron = this.monitorCron().trim();
    if (!name || !cron) return;
    this.create.emit({
      name,
      cronExpression: cron,
      alertEmail: this.monitorEmail().trim() || undefined,
    });
  }
}
