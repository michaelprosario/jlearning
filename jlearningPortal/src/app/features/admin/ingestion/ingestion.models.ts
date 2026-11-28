export type IngestionTrigger = 'SCHEDULED' | 'MANUAL' | 'SOURCE_ADDED';
export type RunStatus = 'RUNNING' | 'SUCCEEDED' | 'PARTIALLY_FAILED' | 'FAILED';
export type SourceRunStatus = 'SUCCEEDED' | 'NOT_MODIFIED' | 'FAILED';

export const TRIGGER_LABELS: Record<IngestionTrigger, string> = {
  SCHEDULED: 'Scheduled',
  MANUAL: 'Manual',
  SOURCE_ADDED: 'Source added',
};

export const RUN_STATUS_LABELS: Record<RunStatus, string> = {
  RUNNING: 'Running',
  SUCCEEDED: 'Succeeded',
  PARTIALLY_FAILED: 'Partially failed',
  FAILED: 'Failed',
};

export const SOURCE_RUN_STATUS_LABELS: Record<SourceRunStatus, string> = {
  SUCCEEDED: 'Succeeded',
  NOT_MODIFIED: 'Not modified',
  FAILED: 'Failed',
};

export interface RunTotals {
  readonly sourcesProcessed: number;
  readonly sourcesFailed: number;
  readonly added: number;
  readonly updated: number;
  readonly skipped: number;
  readonly failed: number;
}

export interface IngestionRunSummary {
  readonly id: string;
  readonly trigger: IngestionTrigger;
  readonly triggeredBy: string | null;
  readonly scopeSourceId: string | null;
  readonly scopeSourceName: string | null;
  readonly status: RunStatus;
  readonly startedAt: string;
  readonly finishedAt: string | null;
  readonly totals: RunTotals;
  readonly failureReason: string | null;
}

export interface SourceRunResult {
  readonly sourceId: string;
  readonly sourceName: string;
  readonly status: SourceRunStatus;
  readonly added: number;
  readonly updated: number;
  readonly skipped: number;
  readonly failed: number;
  readonly errors: readonly string[];
  readonly durationMs: number;
}

export interface IngestionRun extends IngestionRunSummary {
  readonly sourceResults: readonly SourceRunResult[];
}
