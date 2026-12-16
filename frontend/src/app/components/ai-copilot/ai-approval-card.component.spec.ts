import { TestBed } from '@angular/core/testing';
import { vi } from 'vitest';
import { AiApprovalCardComponent } from './ai-approval-card.component';
import { AiActionDto } from '../../core/models/ai.models';

describe('AiApprovalCardComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AiApprovalCardComponent],
    }).compileComponents();
  });

  const pendingAction: AiActionDto = {
    id: 'act-1',
    sessionId: 'sess-1',
    projectId: 'proj-1',
    toolName: 'create_api_endpoint',
    actionPayload: { name: 'Get Users', method: 'GET', url: '/users' },
    riskLevel: 'MEDIUM',
    status: 'PENDING',
    confirmationRequired: true,
    createdAt: '2026-12-16T00:00:00Z',
  };

  it('should render pending risk badge and emit edited payload on confirm', () => {
    const fixture = TestBed.createComponent(AiApprovalCardComponent);
    fixture.componentRef.setInput('action', pendingAction);
    fixture.detectChanges();

    const confirmSpy = vi.fn();
    fixture.componentInstance.confirm.subscribe(confirmSpy);

    expect(fixture.nativeElement.textContent).toContain('MEDIUM');
    expect(fixture.nativeElement.textContent).toContain('create_api_endpoint');

    fixture.componentInstance.payloadJson.set('{"name": "List Users", "method": "GET", "url": "/users"}');
    fixture.componentInstance.onConfirm();

    expect(confirmSpy).toHaveBeenCalledWith({
      actionId: 'act-1',
      editedPayload: { name: 'List Users', method: 'GET', url: '/users' },
    });
  });

  it('should block confirm on invalid JSON and allow rejection with reason', () => {
    const fixture = TestBed.createComponent(AiApprovalCardComponent);
    fixture.componentRef.setInput('action', pendingAction);
    fixture.detectChanges();

    const confirmSpy = vi.fn();
    const rejectSpy = vi.fn();
    fixture.componentInstance.confirm.subscribe(confirmSpy);
    fixture.componentInstance.reject.subscribe(rejectSpy);

    fixture.componentInstance.payloadJson.set('{invalid json');
    fixture.componentInstance.onConfirm();
    fixture.detectChanges();

    expect(confirmSpy).not.toHaveBeenCalled();
    expect(fixture.componentInstance.parseError()).toContain('Invalid JSON');

    fixture.componentInstance.rejectReason.set('Wrong URL');
    fixture.componentInstance.onReject();
    expect(rejectSpy).toHaveBeenCalledWith({ actionId: 'act-1', reason: 'Wrong URL' });
  });
});
