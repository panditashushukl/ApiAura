export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE' | 'HEAD' | 'OPTIONS';
export type ScriptType = 'PRE_REQUEST' | 'POST_RESPONSE';
export type ProjectMemberRole = 'OWNER' | 'EDITOR' | 'MEMBER' | 'VIEWER';

export interface ProjectDto {
  id: string;
  name: string;
  description?: string | null;
  baseUrl?: string | null;
  organizationId?: string | null;
  createdBy?: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateProjectPayload {
  name: string;
  description?: string;
  baseUrl?: string;
}

export interface UpdateProjectPayload {
  name?: string;
  description?: string;
  baseUrl?: string;
}

export interface ProjectMemberDto {
  id: string;
  projectId: string;
  userId: string;
  userName: string;
  userEmail: string;
  role: ProjectMemberRole;
  createdAt: string;
}

export interface EnvironmentDto {
  id: string;
  projectId: string;
  name: string;
  description?: string | null;
  variables: Record<string, unknown>;
  isDefault: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateEnvironmentPayload {
  projectId: string;
  name: string;
  description?: string;
  variables?: Record<string, unknown>;
  isDefault?: boolean;
}

export interface UpdateEnvironmentPayload {
  name?: string;
  description?: string;
  variables?: Record<string, unknown>;
  isDefault?: boolean;
}

export interface FolderDto {
  id: string;
  projectId: string;
  parentFolderId?: string | null;
  name: string;
  description?: string | null;
  sortOrder: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateFolderPayload {
  projectId: string;
  parentFolderId?: string | null;
  name: string;
  description?: string;
  sortOrder?: number;
}

export interface UpdateFolderPayload {
  name?: string;
  description?: string;
  sortOrder?: number;
}

export interface ApiEndpointDto {
  id: string;
  folderId: string;
  projectId: string;
  name: string;
  description?: string | null;
  method: HttpMethod;
  url: string;
  headers?: Record<string, unknown> | null;
  queryParams?: Record<string, unknown> | null;
  body?: string | null;
  authConfig?: Record<string, unknown> | null;
  sortOrder: number;
  createdAt: string;
  updatedAt: string;
}

export interface CreateApiEndpointPayload {
  folderId: string;
  name: string;
  description?: string;
  method: HttpMethod;
  url: string;
  headers?: Record<string, unknown>;
  queryParams?: Record<string, unknown>;
  body?: string;
}

export interface UpdateApiEndpointPayload {
  name?: string;
  description?: string;
  method?: HttpMethod;
  url?: string;
  headers?: Record<string, unknown>;
  queryParams?: Record<string, unknown>;
  body?: string;
}

export interface TestCaseDto {
  id: string;
  apiId: string;
  name: string;
  description?: string | null;
  expectedStatus?: number | null;
  assertions?: Record<string, unknown> | null;
  inputOverrides?: Record<string, unknown> | null;
  enabled: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateTestCasePayload {
  apiId: string;
  name: string;
  description?: string;
  expectedStatus?: number;
  enabled?: boolean;
}

export interface UpdateTestCasePayload {
  name?: string;
  description?: string;
  expectedStatus?: number;
  enabled?: boolean;
}

export interface ScriptDto {
  id: string;
  projectId?: string | null;
  folderId?: string | null;
  apiId?: string | null;
  type: ScriptType;
  language: string;
  content: string;
  enabled: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface CreateScriptPayload {
  projectId?: string;
  folderId?: string;
  apiId?: string;
  type: ScriptType;
  language?: string;
  content: string;
  enabled?: boolean;
}

export interface UpdateScriptPayload {
  type?: ScriptType;
  language?: string;
  content?: string;
  enabled?: boolean;
}

export interface ExecuteHttpPayload {
  method: HttpMethod;
  url: string;
  headers?: Record<string, string>;
  queryParams?: Record<string, string>;
  body?: string;
  environmentId?: string | null;
  timeoutMs?: number;
  followRedirects?: boolean;
}

export interface ExecuteSavedApiPayload {
  environmentId?: string | null;
  headerOverrides?: Record<string, string>;
  queryParamOverrides?: Record<string, string>;
  bodyOverride?: string;
  timeoutMs?: number;
  followRedirects?: boolean;
}

export interface HttpExecutionResponse {
  success: boolean;
  method: HttpMethod;
  resolvedUrl: string;
  statusCode?: number | null;
  statusText?: string | null;
  headers?: Record<string, string[]> | null;
  body?: string | null;
  durationMs: number;
  sizeBytes: number;
  error?: string | null;
}

export interface KeyValuePair {
  key: string;
  value: string;
  enabled: boolean;
}

export interface WorkflowStepPayload {
  apiId: string;
  stepOrder?: number;
  enabled?: boolean;
  delayMs?: number;
  expectedStatus?: number | null;
  extractVariables?: Record<string, string>;
  headerOverrides?: Record<string, string>;
  queryParamOverrides?: Record<string, string>;
  bodyOverride?: string;
  continueOnError?: boolean;
}

export interface WorkflowStepDto {
  id: string;
  apiId: string;
  apiName: string;
  apiMethod: HttpMethod;
  apiUrl: string;
  stepOrder: number;
  enabled: boolean;
  delayMs: number;
  expectedStatus?: number | null;
  extractVariables?: Record<string, string> | null;
  headerOverrides?: Record<string, string> | null;
  queryParamOverrides?: Record<string, string> | null;
  bodyOverride?: string | null;
  continueOnError: boolean;
}

export interface WorkflowDto {
  id: string;
  projectId: string;
  environmentId?: string | null;
  name: string;
  description?: string | null;
  stopOnFailure: boolean;
  createdBy?: string | null;
  steps: WorkflowStepDto[];
  createdAt: string;
  updatedAt: string;
}

export interface CreateWorkflowPayload {
  projectId: string;
  environmentId?: string | null;
  name: string;
  description?: string;
  stopOnFailure?: boolean;
  steps: WorkflowStepPayload[];
}

export interface UpdateWorkflowPayload {
  environmentId?: string | null;
  name?: string;
  description?: string;
  stopOnFailure?: boolean;
  steps?: WorkflowStepPayload[];
}

export interface ExecuteWorkflowPayload {
  environmentId?: string | null;
  stopOnFailure?: boolean;
}

export interface WorkflowStepExecutionResult {
  stepId: string;
  stepOrder: number;
  apiId: string;
  apiName: string;
  method: HttpMethod;
  resolvedUrl: string;
  passed: boolean;
  statusCode?: number | null;
  expectedStatus?: number | null;
  durationMs: number;
  sizeBytes: number;
  extractedVariables?: Record<string, unknown> | null;
  responseBody?: string | null;
  error?: string | null;
}

export interface WorkflowExecutionResponse {
  workflowId: string;
  workflowName: string;
  success: boolean;
  totalSteps: number;
  executedSteps: number;
  passedSteps: number;
  failedSteps: number;
  totalDurationMs: number;
  finalVariables: Record<string, unknown>;
  stepResults: WorkflowStepExecutionResult[];
}
