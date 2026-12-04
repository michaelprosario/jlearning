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

// ING-05: the run's embedding phase

export type EmbeddingSkipReason = 'DISABLED' | 'CANCELLED' | 'LOCK_HELD' | 'ERROR';

export const EMBEDDING_SKIP_LABELS: Record<EmbeddingSkipReason, string> = {
  DISABLED: 'Embeddings are turned off',
  CANCELLED: 'Stopped: the run was cancelled',
  LOCK_HELD: 'Skipped: another embedding pass was running',
  ERROR: 'Stopped by an unexpected error',
};

export interface EmbeddingRunResult {
  readonly model: string | null;
  readonly checked: number;
  readonly embedded: number;
  readonly alreadyEmbedded: number;
  readonly failed: number;
  readonly durationMs: number;
  readonly skippedReason: EmbeddingSkipReason | null;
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
  /** Null for runs from before embeddings, and while the run is in progress. */
  readonly embedding?: EmbeddingRunResult | null;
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
  /** False for a finished run with no item log (expired, or from before item logging). */
  readonly itemLogAvailable: boolean;
}

// ADM-05 ingestion log

export type IngestionLogOutcome = 'ADDED' | 'UPDATED' | 'ITEM_FAILED' | 'SOURCE_FAILED';
export type FailureStage = 'FETCH' | 'PARSE' | 'SAVE' | 'SAVE_CONFLICT' | 'EMBED' | 'UNEXPECTED';
export type RunScope = 'SINGLE_SOURCE' | 'ALL_SOURCES';

export const FAILURE_OUTCOMES: readonly IngestionLogOutcome[] = ['ITEM_FAILED', 'SOURCE_FAILED'];

export const LOG_OUTCOME_LABELS: Record<IngestionLogOutcome, string> = {
  ADDED: 'Added',
  UPDATED: 'Updated',
  ITEM_FAILED: 'Item failed',
  SOURCE_FAILED: 'Source failed',
};

export const FAILURE_STAGE_LABELS: Record<FailureStage, string> = {
  FETCH: 'Feed could not be read',
  PARSE: 'Entry could not be read',
  SAVE: 'Could not be saved',
  SAVE_CONFLICT: 'Changed by another process',
  EMBED: 'Could not be embedded',
  UNEXPECTED: 'Unexpected error',
};

export const RUN_SCOPE_LABELS: Record<RunScope, string> = {
  SINGLE_SOURCE: 'Single source',
  ALL_SOURCES: 'All sources',
};

export interface IngestionLogEntry {
  readonly id: string;
  readonly runId: string;
  readonly trigger: IngestionTrigger;
  readonly runScope: RunScope;
  readonly sourceId: string;
  readonly sourceName: string;
  readonly contentItemId: string | null;
  readonly externalId: string | null;
  readonly itemTitle: string | null;
  readonly outcome: IngestionLogOutcome;
  readonly failureStage: FailureStage | null;
  readonly reason: string | null;
  readonly occurredAt: string;
}

/** Every field is optional; `from` is inclusive and `to` exclusive (ISO instants). */
export interface IngestionLogQuery {
  readonly runId?: string;
  readonly sourceId?: string;
  readonly outcomes?: readonly IngestionLogOutcome[];
  readonly trigger?: IngestionTrigger;
  readonly runScope?: RunScope;
  readonly from?: string;
  readonly to?: string;
  readonly page?: number;
  readonly pageSize?: number;
}

/** How a run is described in the log's Run column. */
export function runLabel(trigger: IngestionTrigger, scope: RunScope): string {
  if (trigger === 'MANUAL') {
    return scope === 'ALL_SOURCES' ? 'Manual (all)' : 'Manual (one source)';
  }
  return TRIGGER_LABELS[trigger];
}
