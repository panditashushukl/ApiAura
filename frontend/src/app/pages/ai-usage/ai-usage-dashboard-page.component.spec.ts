import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { AiChatService } from '../../core/services/ai-chat.service';
import { AiUsageDashboardPageComponent } from './ai-usage-dashboard-page.component';

describe('AiUsageDashboardPageComponent', () => {
  let fixture: ComponentFixture<AiUsageDashboardPageComponent>;

  beforeEach(async () => {
    const aiChatMock = {
      getUsageSummary: vi.fn().mockReturnValue(
        of({
          windowHours: 24,
          freeTierOnly: true,
          totalRequests: 10,
          groqRequests: 6,
          geminiRequests: 4,
          totalTokens: 12450,
          freeTierRequests: 10,
          paidTierRequests: 0,
          averageLatencyMs: 320,
          successRate: 100,
          fallbackCount: 1,
          rateLimitEvents: 0,
          cacheHitRate: 20,
          providerDistribution: { GROQ: 6, GEMINI: 4 },
          modelDistribution: [],
          agentNodeMetrics: [],
        }),
      ),
      getProviderHealth: vi.fn().mockReturnValue(
        of({
          freeTierOnly: true,
          models: [
            {
              provider: 'GROQ',
              modelId: 'llama-3.1-8b-instant',
              displayName: 'Groq Fast',
              enabled: true,
              freeTier: true,
              latencyTier: 'FAST',
              circuitState: 'CLOSED',
              consecutiveFailures: 0,
              totalSuccesses: 6,
              totalFailures: 0,
              requestsLastMinute: 1,
              tokensLastMinute: 250,
              requestsToday: 6,
              tokensToday: 4200,
              rateLimitHits: 0,
              throttled: false,
            },
          ],
        }),
      ),
      getModels: vi.fn().mockReturnValue(of([])),
      getUsageEvents: vi.fn().mockReturnValue(
        of({
          content: [],
          page: 0,
          size: 25,
          totalElements: 0,
          totalPages: 0,
          first: true,
          last: true,
        }),
      ),
    };

    await TestBed.configureTestingModule({
      imports: [AiUsageDashboardPageComponent],
      providers: [provideRouter([]), { provide: AiChatService, useValue: aiChatMock }],
    }).compileComponents();

    fixture = TestBed.createComponent(AiUsageDashboardPageComponent);
    fixture.detectChanges();
  });

  it('renders free-tier badge, traffic split, and circuit breaker health cards', () => {
    const text = fixture.nativeElement.textContent;
    expect(text).toContain('Free-Tier Only');
    expect(text).toContain('Groq (60%)');
    expect(text).toContain('Gemini (40%)');
    expect(text).toContain('llama-3.1-8b-instant');
    expect(text).toContain('CLOSED');
  });
});
