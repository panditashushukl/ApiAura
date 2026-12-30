import { CommonModule } from '@angular/common';
import { Component, computed, effect, inject, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AiChatService } from '../../core/services/ai-chat.service';
import { AiApprovalCardComponent } from './ai-approval-card.component';

@Component({
  selector: 'app-ai-copilot-panel',
  standalone: true,
  imports: [CommonModule, FormsModule, AiApprovalCardComponent],
  templateUrl: './ai-copilot-panel.component.html',
})
export class AiCopilotPanelComponent {
  readonly aiChatService = inject(AiChatService);

  readonly projectId = input<string | null>(null);
  readonly environmentId = input<string | null>(null);
  readonly focusApiId = input<string | null>(null);
  readonly lastExecutionSummary = input<string | null>(null);
  readonly compact = input<boolean>(false);

  readonly closePanel = output<void>();

  readonly promptInput = signal<string>('');
  readonly actionBusy = signal<boolean>(false);

  readonly sessions = this.aiChatService.sessions;
  readonly activeSession = this.aiChatService.activeSession;
  readonly messages = this.aiChatService.messages;
  readonly actions = this.aiChatService.actions;
  readonly isStreaming = this.aiChatService.isStreaming;
  readonly streamingText = this.aiChatService.streamingText;
  readonly activeNode = this.aiChatService.activeNode;
  readonly activeProvider = this.aiChatService.activeProvider;
  readonly activeModel = this.aiChatService.activeModel;
  readonly activeCapability = this.aiChatService.activeCapability;
  readonly activeFallbackUsed = this.aiChatService.activeFallbackUsed;
  readonly errorMessage = this.aiChatService.errorMessage;

  readonly pendingActions = computed(() =>
    this.actions().filter((a) => a.status === 'PENDING'),
  );

  readonly resolvedActions = computed(() =>
    this.actions().filter((a) => a.status !== 'PENDING').slice(0, 6),
  );

  readonly hasPendingApproval = computed(
    () =>
      this.activeSession()?.status === 'PAUSED_FOR_APPROVAL' ||
      this.pendingActions().length > 0,
  );

  readonly quickPrompts = computed(() => {
    const prompts: { label: string; prompt: string }[] = [];
    if (this.lastExecutionSummary()) {
      prompts.push({
        label: '✦ Diagnose Last Response',
        prompt:
          'Analyze the latest HTTP execution result above, explain any errors or anomalies, and suggest fixes or assertions.',
      });
    }
    if (this.focusApiId()) {
      prompts.push({
        label: '✦ Generate Test Cases',
        prompt:
          'Inspect the currently focused API endpoint and create thorough Test Cases covering success status and JSON assertions.',
      });
      prompts.push({
        label: '✦ Write GraalJS Script',
        prompt:
          'Create a sandboxed GraalJS POST_RESPONSE script for the focused API endpoint using aura.test() assertions.',
      });
    }
    prompts.push({
      label: '✦ Inspect Project APIs',
      prompt: 'Summarize all folders, APIs, and environments currently configured in this project.',
    });
    prompts.push({
      label: '✦ Build Workflow',
      prompt:
        'Review the saved APIs in this project and propose a multi-step workflow chaining related endpoints.',
    });
    return prompts;
  });

  private lastLoadedProjectId: string | null = null;

  constructor() {
    effect(() => {
      const pid = this.projectId();
      if (!pid) {
        this.lastLoadedProjectId = null;
        this.aiChatService.resetActiveSession();
        return;
      }
      if (pid !== this.lastLoadedProjectId) {
        this.lastLoadedProjectId = pid;
        this.aiChatService.resetActiveSession();
        this.aiChatService.listSessions(pid).subscribe({
          next: (list) => {
            if (list.length > 0) {
              this.aiChatService.loadSession(list[0].id).subscribe();
            }
          },
        });
      }
    });
  }

  startNewSession(): void {
    const pid = this.projectId();
    if (!pid) return;
    this.aiChatService
      .createSession(pid, { environmentId: this.environmentId() })
      .subscribe();
  }

  onSelectSession(sessionId: string): void {
    if (!sessionId) return;
    this.aiChatService.loadSession(sessionId).subscribe();
  }

  useQuickPrompt(text: string): void {
    this.promptInput.set(text);
    void this.sendPrompt();
  }

  onKeyDown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      void this.sendPrompt();
    }
  }

  async sendPrompt(): Promise<void> {
    const pid = this.projectId();
    const text = this.promptInput().trim();
    if (!pid || !text || this.isStreaming() || this.hasPendingApproval()) {
      return;
    }

    this.promptInput.set('');
    await this.aiChatService.sendMessageStream(pid, {
      message: text,
      environmentId: this.environmentId(),
      focusApiId: this.focusApiId(),
      lastExecutionSummary: this.lastExecutionSummary(),
    });
  }

  onConfirmAction(event: { actionId: string; editedPayload?: Record<string, unknown> }): void {
    this.actionBusy.set(true);
    this.aiChatService
      .confirmAction(event.actionId, { editedPayload: event.editedPayload })
      .subscribe({
        next: () => this.actionBusy.set(false),
        error: (err) => {
          this.aiChatService.errorMessage.set(
            err?.error?.message || 'Failed to confirm AI action',
          );
          this.actionBusy.set(false);
        },
      });
  }

  onRejectAction(event: { actionId: string; reason?: string }): void {
    this.actionBusy.set(true);
    this.aiChatService.rejectAction(event.actionId, event.reason).subscribe({
      next: () => this.actionBusy.set(false),
      error: (err) => {
        this.aiChatService.errorMessage.set(
          err?.error?.message || 'Failed to reject AI action',
        );
        this.actionBusy.set(false);
      },
    });
  }

  formatNodeLabel(node: string | null): string {
    if (!node) return 'Thinking...';
    return node.replace(/_/g, ' ');
  }
}
