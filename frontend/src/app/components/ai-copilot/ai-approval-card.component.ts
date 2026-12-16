import { CommonModule } from '@angular/common';
import { Component, effect, input, output, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AiActionDto } from '../../core/models/ai.models';

@Component({
  selector: 'app-ai-approval-card',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './ai-approval-card.component.html',
})
export class AiApprovalCardComponent {
  readonly action = input.required<AiActionDto>();
  readonly busy = input<boolean>(false);

  readonly confirm = output<{ actionId: string; editedPayload?: Record<string, unknown> }>();
  readonly reject = output<{ actionId: string; reason?: string }>();

  readonly payloadJson = signal<string>('{}');
  readonly showDetails = signal<boolean>(false);
  readonly parseError = signal<string | null>(null);
  readonly rejectReason = signal<string>('');
  readonly showRejectInput = signal<boolean>(false);

  constructor() {
    effect(() => {
      const a = this.action();
      this.payloadJson.set(JSON.stringify(a.actionPayload ?? {}, null, 2));
      this.parseError.set(null);
      if (a.status === 'PENDING') {
        this.showDetails.set(true);
      }
    });
  }

  riskBadgeClass(): string {
    switch (this.action().riskLevel) {
      case 'HIGH':
      case 'CRITICAL':
        return 'bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25';
      case 'MEDIUM':
        return 'bg-bhagwa-500/10 text-bhagwa border-bhagwa-500/25';
      default:
        return 'bg-subtle text-secondary border-app';
    }
  }

  riskGlyph(): string {
    const r = this.action().riskLevel;
    return r === 'HIGH' || r === 'CRITICAL' ? '⚠' : '✦';
  }

  statusBadgeClass(): string {
    switch (this.action().status) {
      case 'SUCCESS':
        return 'bg-emerald-500/10 text-emerald-600 dark:text-emerald-400 border-emerald-500/20';
      case 'FAILED':
      case 'REJECTED':
        return 'bg-rose-500/10 text-rose-600 dark:text-rose-400 border-rose-500/20';
      case 'PENDING':
        return 'bg-amber-500/10 text-amber-600 dark:text-amber-400 border-amber-500/25';
      default:
        return 'bg-bhagwa-500/10 text-bhagwa border-bhagwa-500/25';
    }
  }

  statusGlyph(): string {
    switch (this.action().status) {
      case 'SUCCESS':
        return '✓';
      case 'FAILED':
      case 'REJECTED':
        return '✕';
      case 'PENDING':
        return '⚠';
      default:
        return '✦';
    }
  }

  formattedResult(): string {
    const res = this.action().result;
    if (!res) return '';
    try {
      return JSON.stringify(res, null, 2);
    } catch {
      return String(res);
    }
  }

  onConfirm(): void {
    const raw = this.payloadJson().trim();
    if (!raw) {
      this.confirm.emit({ actionId: this.action().id });
      return;
    }
    try {
      const parsed = JSON.parse(raw) as Record<string, unknown>;
      if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
        this.parseError.set('Parameters must be a valid JSON object.');
        return;
      }
      this.parseError.set(null);
      this.confirm.emit({ actionId: this.action().id, editedPayload: parsed });
    } catch {
      this.parseError.set('Invalid JSON syntax in parameters.');
    }
  }

  onReject(): void {
    const reason = this.rejectReason().trim();
    this.reject.emit({
      actionId: this.action().id,
      reason: reason || undefined,
    });
    this.showRejectInput.set(false);
    this.rejectReason.set('');
  }
}
