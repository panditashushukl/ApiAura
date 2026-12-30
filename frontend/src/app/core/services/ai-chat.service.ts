import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, effect, inject, signal } from '@angular/core';
import { Observable, firstValueFrom, map, tap } from 'rxjs';
import { environment } from '../../../environments/environment.development';
import { ApiCacheService, CACHE_POLICIES } from '../data/api-cache.service';
import {
  AiActionDto,
  AiChatTurnResponse,
  AiMessageDto,
  AiSessionDto,
  AiStreamEvent,
  AiUsageEventDto,
  AiUsageSummaryDto,
  ConfirmAiActionPayload,
  CreateAiSessionPayload,
  ModelDescriptorDto,
  ProviderHealthResponseDto,
  SendAiMessagePayload,
} from '../models/ai.models';
import { ApiResponse } from '../models/auth.models';
import { PageResponse } from '../models/admin.models';
import { AuthService } from './auth.service';

@Injectable({
  providedIn: 'root',
})
export class AiChatService {
  private readonly http = inject(HttpClient);
  private readonly authService = inject(AuthService);
  private readonly apiCache = inject(ApiCacheService);
  private readonly baseUrl = environment.apiBaseUrl;

  readonly sessions = signal<AiSessionDto[]>([]);
  readonly activeSession = signal<AiSessionDto | null>(null);
  readonly messages = signal<AiMessageDto[]>([]);
  readonly actions = signal<AiActionDto[]>([]);

  readonly isLoadingSessions = signal<boolean>(false);
  readonly isStreaming = signal<boolean>(false);
  readonly streamingText = signal<string>('');
  readonly activeNode = signal<string | null>(null);
  readonly activeProvider = signal<string | null>(null);
  readonly activeModel = signal<string | null>(null);
  readonly activeCapability = signal<string | null>(null);
  readonly activeFallbackUsed = signal<boolean>(false);
  readonly errorMessage = signal<string | null>(null);

  /** Incremented whenever an AI action successfully mutates or executes project artifacts. */
  readonly mutatedProjectCounter = signal<number>(0);

  private activeAbortController: AbortController | null = null;

  constructor() {
    effect(() => {
      if (!this.authService.isAuthenticated()) {
        this.sessions.set([]);
        this.resetActiveSession();
      }
    });
  }

  listSessions(projectId: string, forceRefresh = false): Observable<AiSessionDto[]> {
    this.isLoadingSessions.set(true);
    return this.apiCache
      .fetch(
        `ai:sessions:${projectId}`,
        () =>
          this.http
            .get<ApiResponse<AiSessionDto[]>>(`${this.baseUrl}/ai/projects/${projectId}/sessions`, {
              withCredentials: true,
            })
            .pipe(map((res) => res.data || [])),
        CACHE_POLICIES.OPERATIONAL,
        { forceRefresh },
      )
      .pipe(
        tap({
          next: (list) => {
            this.sessions.set(list);
            this.isLoadingSessions.set(false);
          },
          error: () => {
            this.isLoadingSessions.set(false);
          },
        }),
      );
  }

  createSession(projectId: string, payload?: CreateAiSessionPayload): Observable<AiSessionDto> {
    return this.http
      .post<ApiResponse<AiSessionDto>>(
        `${this.baseUrl}/ai/projects/${projectId}/sessions`,
        payload ?? {},
        { withCredentials: true },
      )
      .pipe(
        map((res) => res.data),
        tap((created) => {
          this.apiCache.invalidateByPrefix(`ai:sessions:${projectId}`);
          this.sessions.update((prev) => [created, ...prev]);
          this.setActiveSessionState(created);
        }),
      );
  }

  loadSession(sessionId: string): Observable<AiSessionDto> {
    return this.http
      .get<ApiResponse<AiSessionDto>>(`${this.baseUrl}/ai/sessions/${sessionId}`, {
        withCredentials: true,
      })
      .pipe(
        map((res) => res.data),
        tap((session) => this.setActiveSessionState(session)),
      );
  }

  archiveSession(sessionId: string): Observable<void> {
    return this.http
      .delete<ApiResponse<void>>(`${this.baseUrl}/ai/sessions/${sessionId}`, {
        withCredentials: true,
      })
      .pipe(
        map(() => undefined),
        tap(() => {
          this.apiCache.invalidateByPrefix('ai:sessions:');
          this.sessions.update((prev) => prev.filter((s) => s.id !== sessionId));
          if (this.activeSession()?.id === sessionId) {
            this.resetActiveSession();
          }
        }),
      );
  }

  getUsageSummary(windowHours = 24, forceRefresh = false): Observable<AiUsageSummaryDto> {
    return this.apiCache.fetch(
      `ai:usageSummary:${windowHours}`,
      () =>
        this.http
          .get<ApiResponse<AiUsageSummaryDto>>(`${this.baseUrl}/ai/usage/summary`, {
            params: { windowHours: String(windowHours) },
            withCredentials: true,
          })
          .pipe(map((res) => res.data)),
      CACHE_POLICIES.TELEMETRY,
      { forceRefresh },
    );
  }

  getUsageEvents(filters?: {
    provider?: string;
    modelId?: string;
    success?: boolean | null;
    fallbackUsed?: boolean | null;
    rateLimited?: boolean | null;
    page?: number;
    size?: number;
  }): Observable<PageResponse<AiUsageEventDto>> {
    let params = new HttpParams();
    if (filters?.provider) params = params.set('provider', filters.provider);
    if (filters?.modelId) params = params.set('modelId', filters.modelId);
    if (filters?.success !== null && filters?.success !== undefined) {
      params = params.set('success', String(filters.success));
    }
    if (filters?.fallbackUsed !== null && filters?.fallbackUsed !== undefined) {
      params = params.set('fallbackUsed', String(filters.fallbackUsed));
    }
    if (filters?.rateLimited !== null && filters?.rateLimited !== undefined) {
      params = params.set('rateLimited', String(filters.rateLimited));
    }
    params = params.set('page', String(filters?.page ?? 0));
    params = params.set('size', String(filters?.size ?? 25));

    return this.http
      .get<ApiResponse<PageResponse<AiUsageEventDto>>>(`${this.baseUrl}/ai/usage/events`, {
        params,
        withCredentials: true,
      })
      .pipe(map((res) => res.data));
  }

  getProviderHealth(forceRefresh = false): Observable<ProviderHealthResponseDto> {
    return this.apiCache.fetch(
      'ai:providerHealth',
      () =>
        this.http
          .get<ApiResponse<ProviderHealthResponseDto>>(`${this.baseUrl}/ai/providers/health`, {
            withCredentials: true,
          })
          .pipe(map((res) => res.data)),
      CACHE_POLICIES.TELEMETRY,
      { forceRefresh },
    );
  }

  getModels(forceRefresh = false): Observable<ModelDescriptorDto[]> {
    return this.apiCache.fetch(
      'ai:models',
      () =>
        this.http
          .get<ApiResponse<ModelDescriptorDto[]>>(`${this.baseUrl}/ai/models`, {
            withCredentials: true,
          })
          .pipe(map((res) => res.data || [])),
      CACHE_POLICIES.CATALOG,
      { forceRefresh },
    );
  }

  sendMessageSync(sessionId: string, payload: SendAiMessagePayload): Observable<AiChatTurnResponse> {
    return this.http
      .post<ApiResponse<AiChatTurnResponse>>(
        `${this.baseUrl}/ai/sessions/${sessionId}/messages`,
        payload,
        { withCredentials: true },
      )
      .pipe(
        map((res) => res.data),
        tap((turn) => this.applyTurnResponse(turn)),
      );
  }

  async sendMessageStream(
    projectId: string,
    payload: SendAiMessagePayload,
  ): Promise<void> {
    this.errorMessage.set(null);

    let session = this.activeSession();
    if (!session || session.projectId !== projectId) {
      session = await firstValueFrom(
        this.createSession(projectId, { environmentId: payload.environmentId ?? null }),
      );
    }

    const optimisticUserMsg: AiMessageDto = {
      id: 'temp-' + Date.now(),
      sessionId: session.id,
      role: 'USER',
      content: payload.message,
      createdAt: new Date().toISOString(),
    };
    this.messages.update((prev) => [...prev, optimisticUserMsg]);

    this.isStreaming.set(true);
    this.streamingText.set('');
    this.activeNode.set('load_context');

    this.activeAbortController?.abort();
    const abortController = new AbortController();
    this.activeAbortController = abortController;

    const url = `${this.baseUrl}/ai/sessions/${session.id}/messages/stream`;

    try {
      let response = await this.performStreamFetch(url, payload, abortController.signal);
      if (response.status === 401) {
        await firstValueFrom(this.authService.refreshToken());
        response = await this.performStreamFetch(url, payload, abortController.signal);
      }

      if (!response.ok) {
        let message = `AI request failed (${response.status})`;
        try {
          const errBody = await response.json();
          if (errBody?.message) {
            message = errBody.message;
          }
        } catch {
          // ignore JSON parse failure
        }
        throw new Error(message);
      }

      if (!response.body) {
        const turn = await firstValueFrom(this.sendMessageSync(session.id, payload));
        this.applyTurnResponse(turn, optimisticUserMsg.id);
        return;
      }

      const reader = response.body.getReader();
      const decoder = new TextDecoder();
      let buffer = '';

      while (true) {
        const { done, value } = await reader.read();
        if (done) {
          break;
        }
        buffer += decoder.decode(value, { stream: true });
        const frames = buffer.split(/\r?\n\r?\n/);
        buffer = frames.pop() ?? '';

        for (const frame of frames) {
          this.processSseFrame(frame, optimisticUserMsg.id);
        }
      }

      if (buffer.trim()) {
        this.processSseFrame(buffer, optimisticUserMsg.id);
      }
    } catch (err: unknown) {
      if ((err as { name?: string })?.name !== 'AbortError') {
        const msg = err instanceof Error ? err.message : 'Streaming failed';
        this.errorMessage.set(msg);
      }
    } finally {
      this.isStreaming.set(false);
      this.streamingText.set('');
      this.activeNode.set(null);
      if (this.activeAbortController === abortController) {
        this.activeAbortController = null;
      }
    }
  }

  cancelStream(): void {
    this.activeAbortController?.abort();
    this.isStreaming.set(false);
    this.streamingText.set('');
    this.activeNode.set(null);
  }

  confirmAction(actionId: string, payload?: ConfirmAiActionPayload): Observable<AiChatTurnResponse> {
    this.errorMessage.set(null);
    return this.http
      .post<ApiResponse<AiChatTurnResponse>>(
        `${this.baseUrl}/ai/actions/${actionId}/confirm`,
        payload ?? {},
        { withCredentials: true },
      )
      .pipe(
        map((res) => res.data),
        tap((turn) => this.applyTurnResponse(turn)),
      );
  }

  rejectAction(actionId: string, reason?: string): Observable<AiChatTurnResponse> {
    this.errorMessage.set(null);
    return this.http
      .post<ApiResponse<AiChatTurnResponse>>(
        `${this.baseUrl}/ai/actions/${actionId}/reject`,
        { reason },
        { withCredentials: true },
      )
      .pipe(
        map((res) => res.data),
        tap((turn) => this.applyTurnResponse(turn)),
      );
  }

  resetActiveSession(): void {
    this.cancelStream();
    this.activeSession.set(null);
    this.messages.set([]);
    this.actions.set([]);
    this.activeProvider.set(null);
    this.activeModel.set(null);
    this.activeCapability.set(null);
    this.activeFallbackUsed.set(false);
    this.errorMessage.set(null);
  }

  private performStreamFetch(
    url: string,
    payload: SendAiMessagePayload,
    signal: AbortSignal,
  ): Promise<Response> {
    return fetch(url, {
      method: 'POST',
      credentials: 'include',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'text/event-stream',
      },
      body: JSON.stringify(payload),
      signal,
    });
  }

  private processSseFrame(rawFrame: string, tempUserMessageId: string): void {
    const dataLines = rawFrame
      .split(/\r?\n/)
      .filter((line) => line.startsWith('data:'))
      .map((line) => line.slice(5).trimStart());

    if (dataLines.length === 0) {
      return;
    }

    const rawJson = dataLines.join('\n');
    let event: AiStreamEvent;
    try {
      event = JSON.parse(rawJson) as AiStreamEvent;
    } catch {
      return;
    }

    switch (event.type) {
      case 'NODE_STATUS':
        if (event.node) {
          this.activeNode.set(event.node);
        }
        if (event.provider) this.activeProvider.set(event.provider);
        if (event.model) this.activeModel.set(event.model);
        if (event.capability) this.activeCapability.set(event.capability);
        if (event.fallbackUsed !== undefined && event.fallbackUsed !== null) {
          this.activeFallbackUsed.set(event.fallbackUsed);
        }
        break;
      case 'TOKEN':
        if (event.token) {
          this.streamingText.update((prev) => prev + event.token);
        }
        break;
      case 'TOOL_RESULT':
        if (event.action) {
          this.upsertActions([event.action]);
          if (event.action.status === 'SUCCESS' && event.action.riskLevel !== 'LOW') {
            this.mutatedProjectCounter.update((c) => c + 1);
          }
        }
        break;
      case 'ACTION_REQUIRED':
        if (event.actions) {
          this.upsertActions(event.actions);
        }
        if (event.message) {
          this.appendOrReplaceTempMessage(event.message, tempUserMessageId);
        }
        if (event.sessionStatus) {
          this.updateSessionStatus(event.sessionStatus);
        }
        this.streamingText.set('');
        break;
      case 'TURN_COMPLETE':
        if (event.actions) {
          this.upsertActions(event.actions);
          if (event.actions.some((a) => a.status === 'SUCCESS' && a.riskLevel !== 'LOW')) {
            this.mutatedProjectCounter.update((c) => c + 1);
          }
        }
        if (event.message) {
          this.appendOrReplaceTempMessage(event.message, tempUserMessageId);
        }
        if (event.sessionStatus) {
          this.updateSessionStatus(event.sessionStatus);
        }
        this.streamingText.set('');
        break;
      case 'ERROR':
        this.errorMessage.set(event.error || 'AI execution failed');
        break;
    }
  }

  private setActiveSessionState(session: AiSessionDto): void {
    this.activeSession.set(session);
    this.messages.set(session.messages ?? []);
    this.actions.set(session.actions ?? []);
    this.errorMessage.set(null);
  }

  private applyTurnResponse(turn: AiChatTurnResponse, tempUserMsgId?: string): void {
    this.updateSessionStatus(turn.sessionStatus);

    if (turn.userMessage) {
      this.appendOrReplaceTempMessage(turn.userMessage, tempUserMsgId);
    }
    if (turn.actions && turn.actions.length > 0) {
      this.upsertActions(turn.actions);
      if (turn.actions.some((a) => a.status === 'SUCCESS' && a.riskLevel !== 'LOW')) {
        this.mutatedProjectCounter.update((c) => c + 1);
      }
    }
    if (turn.assistantMessage) {
      this.messages.update((prev) => {
        const filtered = tempUserMsgId
          ? prev.filter((m) => m.id !== tempUserMsgId || m.role !== 'ASSISTANT')
          : prev;
        if (filtered.some((m) => m.id === turn.assistantMessage!.id)) {
          return filtered;
        }
        return [...filtered, turn.assistantMessage!];
      });
    }
  }

  private appendOrReplaceTempMessage(message: AiMessageDto, tempUserMsgId?: string): void {
    this.messages.update((prev) => {
      const cleaned =
        message.role === 'USER' && tempUserMsgId
          ? prev.filter((m) => m.id !== tempUserMsgId)
          : prev;
      if (cleaned.some((m) => m.id === message.id)) {
        return cleaned.map((m) => (m.id === message.id ? message : m));
      }
      return [...cleaned, message];
    });
  }

  private upsertActions(incoming: AiActionDto[]): void {
    this.actions.update((prev) => {
      const mapById = new Map(prev.map((a) => [a.id, a]));
      for (const item of incoming) {
        mapById.set(item.id, item);
      }
      return Array.from(mapById.values()).sort(
        (a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime(),
      );
    });
  }

  private updateSessionStatus(status: AiSessionDto['status']): void {
    const active = this.activeSession();
    if (!active) return;
    const updated = { ...active, status };
    this.activeSession.set(updated);
    this.sessions.update((prev) => prev.map((s) => (s.id === active.id ? updated : s)));
  }
}
