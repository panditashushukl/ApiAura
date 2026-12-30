import { HttpMethod, KeyValuePair } from '../../../core/models/workspace.models';

export interface EditableWorkflowStep {
  localId: string;
  apiId: string;
  apiName: string;
  apiMethod: HttpMethod;
  apiUrl: string;
  enabled: boolean;
  delayMs: number;
  expectedStatus: number | null;
  continueOnError: boolean;
  bodyOverride: string;
  extractPairs: KeyValuePair[];
  expanded: boolean;
}

let nextStepLocalId = 1;

export function createStepLocalId(): string {
  return `wf-step-${nextStepLocalId++}`;
}
