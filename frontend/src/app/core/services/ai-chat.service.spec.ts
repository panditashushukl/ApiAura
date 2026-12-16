import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { vi } from 'vitest';
import { AiChatService } from './ai-chat.service';

describe('AiChatService', () => {
  let service: AiChatService;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AiChatService);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpTesting.verify();
    vi.restoreAllMocks();
  });

  it('should list and create AI sessions with credentials', () => {
    service.listSessions('proj-1').subscribe((list) => {
      expect(list.length).toBe(1);
      expect(list[0].title).toBe('Inspect Users API');
    });

    const listReq = httpTesting.expectOne('http://localhost:8080/api/v1/ai/projects/proj-1/sessions');
    expect(listReq.request.method).toBe('GET');
    expect(listReq.request.withCredentials).toBe(true);
    listReq.flush({
      success: true,
      data: [
        {
          id: 'sess-1',
          projectId: 'proj-1',
          title: 'Inspect Users API',
          status: 'ACTIVE',
          createdAt: '2026-12-16T00:00:00Z',
          updatedAt: '2026-12-16T00:00:00Z',
        },
      ],
    });

    service.createSession('proj-1', { title: 'New Chat' }).subscribe((created) => {
      expect(created.id).toBe('sess-2');
      expect(service.activeSession()?.id).toBe('sess-2');
    });

    const createReq = httpTesting.expectOne('http://localhost:8080/api/v1/ai/projects/proj-1/sessions');
    expect(createReq.request.method).toBe('POST');
    expect(createReq.request.withCredentials).toBe(true);
    createReq.flush({
      success: true,
      data: {
        id: 'sess-2',
        projectId: 'proj-1',
        title: 'New Chat',
        status: 'ACTIVE',
        createdAt: '2026-12-16T00:00:00Z',
        updatedAt: '2026-12-16T00:00:00Z',
      },
    });
  });

  it('should confirm and reject actions while updating signals and mutation counter', () => {
    service.activeSession.set({
      id: 'sess-1',
      projectId: 'proj-1',
      title: 'Test',
      status: 'PAUSED_FOR_APPROVAL',
      createdAt: '2026-12-16T00:00:00Z',
      updatedAt: '2026-12-16T00:00:00Z',
    });

    service.confirmAction('act-1', { editedPayload: { name: 'Updated API' } }).subscribe((turn) => {
      expect(turn.sessionStatus).toBe('ACTIVE');
      expect(service.mutatedProjectCounter()).toBe(1);
    });

    const confirmReq = httpTesting.expectOne('http://localhost:8080/api/v1/ai/actions/act-1/confirm');
    expect(confirmReq.request.method).toBe('POST');
    expect(confirmReq.request.withCredentials).toBe(true);
    expect(confirmReq.request.body).toEqual({ editedPayload: { name: 'Updated API' } });
    confirmReq.flush({
      success: true,
      data: {
        sessionStatus: 'ACTIVE',
        awaitingConfirmation: false,
        assistantMessage: {
          id: 'msg-2',
          sessionId: 'sess-1',
          role: 'ASSISTANT',
          content: 'Created Updated API.',
          createdAt: '2026-12-16T00:01:00Z',
        },
        actions: [
          {
            id: 'act-1',
            sessionId: 'sess-1',
            projectId: 'proj-1',
            toolName: 'create_api_endpoint',
            actionPayload: { name: 'Updated API' },
            riskLevel: 'MEDIUM',
            status: 'SUCCESS',
            confirmationRequired: true,
            createdAt: '2026-12-16T00:00:30Z',
          },
        ],
      },
    });

    service.rejectAction('act-2', 'Unsafe endpoint').subscribe((turn) => {
      expect(turn.actions[0].status).toBe('REJECTED');
      expect(service.mutatedProjectCounter()).toBe(1);
    });

    const rejectReq = httpTesting.expectOne('http://localhost:8080/api/v1/ai/actions/act-2/reject');
    expect(rejectReq.request.method).toBe('POST');
    expect(rejectReq.request.body).toEqual({ reason: 'Unsafe endpoint' });
    rejectReq.flush({
      success: true,
      data: {
        sessionStatus: 'ACTIVE',
        awaitingConfirmation: false,
        actions: [
          {
            id: 'act-2',
            sessionId: 'sess-1',
            projectId: 'proj-1',
            toolName: 'execute_adhoc_http',
            actionPayload: {},
            riskLevel: 'HIGH',
            status: 'REJECTED',
            confirmationRequired: true,
            createdAt: '2026-12-16T00:01:30Z',
          },
        ],
      },
    });
  });

  it('should parse SSE token and action_required frames via fetch with credentials', async () => {
    service.activeSession.set({
      id: 'sess-stream',
      projectId: 'proj-1',
      title: 'Stream Session',
      status: 'ACTIVE',
      createdAt: '2026-12-16T00:00:00Z',
      updatedAt: '2026-12-16T00:00:00Z',
    });

    const encoder = new TextEncoder();
    const ssePayload = [
      'event: node_status\ndata: {"type":"NODE_STATUS","node":"planner_agent"}\n\n',
      'event: token\ndata: {"type":"TOKEN","node":"planner_agent","token":"Hello "}\n\n',
      'event: action_required\ndata: {"type":"ACTION_REQUIRED","sessionStatus":"PAUSED_FOR_APPROVAL","message":{"id":"m-1","sessionId":"sess-stream","role":"ASSISTANT","content":"Confirm create_folder","createdAt":"2026-12-16T00:00:01Z"},"actions":[{"id":"a-1","sessionId":"sess-stream","projectId":"proj-1","toolName":"create_folder","actionPayload":{"name":"Auth"},"riskLevel":"MEDIUM","status":"PENDING","confirmationRequired":true,"createdAt":"2026-12-16T00:00:01Z"}]}\n\n',
    ].join('');

    const readable = new ReadableStream({
      start(controller) {
        controller.enqueue(encoder.encode(ssePayload));
        controller.close();
      },
    });

    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(readable, {
        status: 200,
        headers: { 'Content-Type': 'text/event-stream' },
      }),
    );

    await service.sendMessageStream('proj-1', { message: 'Create an Auth folder' });

    expect(fetchSpy).toHaveBeenCalledWith(
      'http://localhost:8080/api/v1/ai/sessions/sess-stream/messages/stream',
      expect.objectContaining({
        method: 'POST',
        credentials: 'include',
      }),
    );
    expect(service.activeSession()?.status).toBe('PAUSED_FOR_APPROVAL');
    expect(service.actions().length).toBe(1);
    expect(service.actions()[0].status).toBe('PENDING');
    expect(service.messages().some((m) => m.content === 'Confirm create_folder')).toBe(true);
  });
});
