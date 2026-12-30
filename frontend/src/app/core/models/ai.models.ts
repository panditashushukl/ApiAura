export type AiSessionStatus = 'ACTIVE' | 'PAUSED_FOR_APPROVAL' | 'ARCHIVED';
export type AiMessageRole = 'USER' | 'ASSISTANT' | 'SYSTEM' | 'TOOL';
export type AiActionRisk = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export type AiActionStatus = 'PENDING' | 'CONFIRMED' | 'REJECTED' | 'RUNNING' | 'SUCCESS' | 'FAILED';

export interface AiMessageDto {
  id: string;
  sessionId: string;
  role: AiMessageRole;
  content: string;
  model?: string | null;
  tokenCount?: number | null;
  toolCalls?: Record<string, unknown>[] | null;
  traceId?: string | null;
  createdAt: string;
}

export interface AiActionDto {
  id: string;
  sessionId: string;
  messageId?: string | null;
  projectId: string;
  toolName: string;
  toolCallId?: string | null;
  resourceType?: string | null;
  resourceId?: string | null;
  actionPayload: Record<string, unknown>;
  riskLevel: AiActionRisk;
  status: AiActionStatus;
  confirmationRequired: boolean;
  confirmed?: boolean | null;
  confirmedBy?: string | null;
  confirmedAt?: string | null;
  result?: Record<string, unknown> | null;
  errorMessage?: string | null;
  executedAt?: string | null;
  createdAt: string;
}

export interface AiSessionDto {
  id: string;
  projectId: string;
  environmentId?: string | null;
  title: string;
  status: AiSessionStatus;
  createdAt: string;
  updatedAt: string;
  messages?: AiMessageDto[];
  actions?: AiActionDto[];
}

export interface AiChatTurnResponse {
  sessionStatus: AiSessionStatus;
  userMessage?: AiMessageDto | null;
  assistantMessage?: AiMessageDto | null;
  actions: AiActionDto[];
  awaitingConfirmation: boolean;
  interruptionNode?: string | null;
}

export interface AiStreamEvent {
  type: 'NODE_STATUS' | 'TOKEN' | 'ACTION_REQUIRED' | 'TOOL_RESULT' | 'TURN_COMPLETE' | 'ERROR';
  node?: string | null;
  token?: string | null;
  provider?: string | null;
  model?: string | null;
  capability?: string | null;
  fallbackUsed?: boolean | null;
  message?: AiMessageDto | null;
  action?: AiActionDto | null;
  actions?: AiActionDto[] | null;
  sessionStatus?: AiSessionStatus | null;
  error?: string | null;
}

export interface AiUsageModelMetricDto {
  provider: string;
  modelId: string;
  requests: number;
  tokens: number;
  averageLatencyMs: number;
  successRate: number;
  freeTier: boolean;
}

export interface AiAgentNodeMetricDto {
  agentNode: string;
  executions: number;
  averageDurationMs: number;
}

export interface AiUsageSummaryDto {
  windowHours: number;
  freeTierOnly: boolean;
  totalRequests: number;
  groqRequests: number;
  geminiRequests: number;
  totalTokens: number;
  freeTierRequests: number;
  paidTierRequests: number;
  averageLatencyMs: number;
  successRate: number;
  fallbackCount: number;
  rateLimitEvents: number;
  cacheHitRate: number;
  providerDistribution: Record<string, number>;
  modelDistribution: AiUsageModelMetricDto[];
  agentNodeMetrics: AiAgentNodeMetricDto[];
}

export interface AiUsageEventDto {
  id: string;
  projectId?: string | null;
  sessionId?: string | null;
  provider: string;
  modelId: string;
  taskCapability: string;
  agentNode?: string | null;
  promptTokens: number;
  completionTokens: number;
  totalTokens: number;
  latencyMs: number;
  success: boolean;
  fallbackUsed: boolean;
  rateLimited: boolean;
  freeTier: boolean;
  cacheHit: boolean;
  errorCategory?: string | null;
  routingReason?: string | null;
  traceId?: string | null;
  createdAt: string;
}

export interface ProviderModelHealthDto {
  provider: 'GROQ' | 'GEMINI';
  modelId: string;
  displayName: string;
  enabled: boolean;
  freeTier: boolean;
  latencyTier: string;
  circuitState: 'CLOSED' | 'OPEN' | 'HALF_OPEN';
  consecutiveFailures: number;
  totalSuccesses: number;
  totalFailures: number;
  lastFailureCategory?: string | null;
  lastErrorMessage?: string | null;
  openUntil?: string | null;
  requestsLastMinute: number;
  tokensLastMinute: number;
  requestsToday: number;
  tokensToday: number;
  rateLimitHits: number;
  remainingRequestsHeader?: number | null;
  remainingTokensHeader?: number | null;
  retryAfterUntil?: string | null;
  throttled: boolean;
}

export interface ProviderHealthResponseDto {
  freeTierOnly: boolean;
  models: ProviderModelHealthDto[];
}

export interface ModelDescriptorDto {
  provider: 'GROQ' | 'GEMINI';
  modelId: string;
  displayName: string;
  contextWindow: number;
  maxOutputTokens: number;
  codingScore: number;
  reasoningScore: number;
  latencyTier: string;
  structuredOutput: boolean;
  toolCalling: boolean;
  streaming: boolean;
  freeTier: boolean;
  enabled: boolean;
  capabilities: string[];
}

export interface CreateAiSessionPayload {
  title?: string;
  environmentId?: string | null;
}

export interface SendAiMessagePayload {
  message: string;
  environmentId?: string | null;
  focusApiId?: string | null;
  lastExecutionSummary?: string | null;
}

export interface ConfirmAiActionPayload {
  editedPayload?: Record<string, unknown>;
  reason?: string;
}
