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
  message?: AiMessageDto | null;
  action?: AiActionDto | null;
  actions?: AiActionDto[] | null;
  sessionStatus?: AiSessionStatus | null;
  error?: string | null;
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
