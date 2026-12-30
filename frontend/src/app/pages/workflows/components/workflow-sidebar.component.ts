import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, computed, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { WorkflowDto } from '../../../core/models/workspace.models';

@Component({
  selector: 'app-workflow-sidebar',
  standalone: true,
  imports: [CommonModule, FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <aside class="w-full md:w-64 lg:w-72 border-b md:border-b-0 md:border-r border-app bg-surface flex flex-col shrink-0 overflow-hidden max-h-60 md:max-h-none">
      <div class="p-3 border-b border-app flex items-center justify-between gap-2 shrink-0">
        <div class="flex items-center gap-2 min-w-0">
          <span class="text-[10px] font-extrabold uppercase tracking-wider text-muted truncate">Saved Workflows</span>
          <span class="text-[10px] font-mono px-1.5 py-0.5 rounded-full bg-subtle border border-app text-muted leading-none">
            {{ workflows().length }}
          </span>
        </div>
        @if (canEdit()) {
          <button
            type="button"
            (click)="newDraft.emit()"
            class="btn-secondary px-2.5 py-1 text-[11px] rounded-lg cursor-pointer shrink-0"
          >
            + New
          </button>
        }
      </div>

      @if (workflows().length > 0) {
        <div class="p-2.5 border-b border-subtle shrink-0">
          <input
            type="search"
            [ngModel]="searchTerm()"
            (ngModelChange)="searchTerm.set($event)"
            placeholder="Filter workflows..."
            aria-label="Filter saved workflows"
            class="input-aura w-full px-3 py-1.5 text-xs"
          />
        </div>
      }

      <div class="flex-1 overflow-y-auto p-2 space-y-1">
        @for (wf of filteredWorkflows(); track wf.id) {
          <div
            role="button"
            tabindex="0"
            (click)="selectWorkflow.emit(wf)"
            (keydown.enter)="selectWorkflow.emit(wf)"
            (keydown.space)="$event.preventDefault(); selectWorkflow.emit(wf)"
            class="flex items-center justify-between gap-2 px-3 py-2.5 rounded-xl cursor-pointer text-xs transition-colors group border"
            [ngClass]="
              selectedWorkflowId() === wf.id
                ? 'bg-bhagwa-500/15 text-main font-semibold border-bhagwa-500/35'
                : 'text-secondary hover:bg-surface-hover hover:text-main border-transparent'
            "
          >
            <div class="min-w-0 flex-1 space-y-0.5">
              <p class="truncate text-main">{{ wf.name }}</p>
              <div class="flex items-center gap-2 text-[10px] text-muted">
                <span>{{ wf.steps.length }} {{ wf.steps.length === 1 ? 'step' : 'steps' }}</span>
                @if (wf.stopOnFailure) {
                  <span>• fail-fast</span>
                }
              </div>
            </div>
            @if (canEdit()) {
              <button
                type="button"
                (click)="deleteWorkflow.emit({ id: wf.id, event: $event })"
                class="opacity-70 md:opacity-0 md:group-hover:opacity-100 md:group-focus-within:opacity-100 focus:opacity-100 text-rose-600 dark:text-rose-400 hover:bg-rose-500/10 rounded-md px-1.5 py-0.5 text-[11px] cursor-pointer transition-opacity shrink-0"
                title="Delete workflow"
                [attr.aria-label]="'Delete workflow ' + wf.name"
              >
                ✕
              </button>
            }
          </div>
        } @empty {
          <p class="text-xs text-muted p-4 text-center leading-relaxed">
            @if (workflows().length === 0) {
              No workflows saved yet. Draft one in the builder and click Create Workflow.
            } @else {
              No workflows match "{{ searchTerm() }}".
            }
          </p>
        }
      </div>
    </aside>
  `,
})
export class WorkflowSidebarComponent {
  readonly workflows = input.required<WorkflowDto[]>();
  readonly selectedWorkflowId = input<string | null>(null);
  readonly canEdit = input<boolean>(false);

  readonly newDraft = output<void>();
  readonly selectWorkflow = output<WorkflowDto>();
  readonly deleteWorkflow = output<{ id: string; event: Event }>();

  readonly searchTerm = signal<string>('');

  readonly filteredWorkflows = computed(() => {
    const q = this.searchTerm().trim().toLowerCase();
    const list = this.workflows();
    if (!q) return list;
    return list.filter(
      (wf) =>
        wf.name.toLowerCase().includes(q) ||
        (wf.description ?? '').toLowerCase().includes(q),
    );
  });
}
