import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input } from '@angular/core';
import { WorkflowExecutionResponse } from '../../../core/models/workspace.models';
import { methodBadgeClass, statusBadgeClass } from '../../../shared/ui/http-badges.util';

@Component({
  selector: 'app-workflow-execution-report',
  standalone: true,
  imports: [CommonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @let r = report();
    <div class="bg-surface border border-app rounded-2xl p-5 space-y-4">
      <div class="flex flex-wrap items-center justify-between gap-3 border-b border-subtle pb-3">
        <div class="flex flex-wrap items-center gap-3">
          <span
            class="px-2.5 py-1 rounded-lg border text-xs font-bold"
            [ngClass]="
              r.success
                ? 'text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border-emerald-500/20'
                : 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20'
            "
          >
            {{ r.success ? '✓ Workflow Passed' : '✕ Workflow Failed' }}
          </span>
          <span class="text-xs text-secondary">
            Executed <strong class="text-main">{{ r.executedSteps }}/{{ r.totalSteps }}</strong> steps
            (<span class="text-emerald-600 dark:text-emerald-400 font-semibold">{{ r.passedSteps }} passed</span>,
            <span class="text-rose-600 dark:text-rose-400 font-semibold">{{ r.failedSteps }} failed</span>)
          </span>
        </div>
        <span class="text-xs text-muted">
          Total Time: <strong class="text-main font-mono">{{ r.totalDurationMs }} ms</strong>
        </span>
      </div>

      @if (finalVariableEntries().length > 0) {
        <div class="bg-subtle border border-app rounded-xl p-3 space-y-1.5">
          <p class="text-[10px] font-extrabold uppercase tracking-wider text-muted">Runtime Variables</p>
          <div class="flex flex-wrap gap-2">
            @for (v of finalVariableEntries(); track v.key) {
              <span class="text-[11px] font-mono px-2 py-0.5 rounded bg-surface border border-app text-main break-all">
                {{ v.key }} = {{ v.value }}
              </span>
            }
          </div>
        </div>
      }

      <div class="space-y-2.5">
        @for (res of r.stepResults; track res.stepId || $index) {
          <div class="border border-app rounded-xl p-4 space-y-2 bg-app">
            <div class="flex flex-wrap items-center justify-between gap-2">
              <div class="flex flex-wrap items-center gap-2 min-w-0">
                <span
                  class="text-[10px] font-bold px-2 py-0.5 rounded border shrink-0"
                  [ngClass]="
                    res.passed
                      ? 'text-emerald-600 dark:text-emerald-400 bg-emerald-500/10 border-emerald-500/20'
                      : 'text-rose-600 dark:text-rose-400 bg-rose-500/10 border-rose-500/20'
                  "
                >
                  {{ res.passed ? 'PASS' : 'FAIL' }}
                </span>
                <span
                  class="text-[10px] font-bold px-1.5 py-0.5 rounded border shrink-0"
                  [ngClass]="methodClass(res.method)"
                >
                  {{ res.method }}
                </span>
                <span class="text-xs font-bold text-main">{{ res.apiName }}</span>
                <span class="text-[11px] font-mono text-muted break-all">{{ res.resolvedUrl }}</span>
              </div>
              <div class="flex items-center gap-2 text-xs shrink-0">
                @if (res.statusCode) {
                  <span class="text-[11px] font-bold px-2 py-0.5 rounded border" [ngClass]="statusClass(res.statusCode)">
                    HTTP {{ res.statusCode }}
                  </span>
                }
                <span class="text-muted font-mono">{{ res.durationMs }} ms</span>
              </div>
            </div>

            @if (res.error) {
              <p class="text-xs font-mono text-rose-600 dark:text-rose-400 bg-rose-500/10 border border-rose-500/20 rounded-lg px-3 py-2">
                {{ res.error }}
              </p>
            }

            @if (entriesOf(res.extractedVariables).length > 0) {
              <div class="flex flex-wrap gap-1.5">
                @for (ext of entriesOf(res.extractedVariables); track ext.key) {
                  <span class="text-[10px] font-mono px-2 py-0.5 rounded bg-bhagwa-500/10 text-bhagwa border border-bhagwa-500/25 break-all">
                    Extracted {{ ext.key }} = {{ ext.value }}
                  </span>
                }
              </div>
            }

            @if (res.responseBody) {
              <pre class="text-[11px] font-mono text-secondary bg-surface border border-subtle rounded-lg p-2.5 max-h-40 overflow-y-auto whitespace-pre-wrap break-words">{{ res.responseBody }}</pre>
            }
          </div>
        }
      </div>
    </div>
  `,
})
export class WorkflowExecutionReportComponent {
  readonly report = input.required<WorkflowExecutionResponse>();

  readonly methodClass = methodBadgeClass;
  readonly statusClass = statusBadgeClass;

  readonly finalVariableEntries = computed(() =>
    this.entriesOf(this.report().finalVariables),
  );

  entriesOf(obj?: Record<string, unknown> | null): { key: string; value: string }[] {
    if (!obj) return [];
    return Object.entries(obj).map(([key, v]) => ({
      key,
      value: v != null ? String(v) : '',
    }));
  }
}
