import { EmbeddingRunResult } from '../ingestion/ingestion.models';

export type VectorIndexStatus = 'READY' | 'BUILDING' | 'MISSING' | 'NOT_APPLICABLE';
export type EmbeddingScope = 'PENDING' | 'ALL';

export const INDEX_STATUS_LABELS: Record<VectorIndexStatus, string> = {
  READY: 'Index ready',
  BUILDING: 'Index building',
  MISSING: 'No index',
  NOT_APPLICABLE: 'Exact search',
};

/** ADM-06 status card. */
export interface EmbeddingStatus {
  readonly enabled: boolean;
  readonly model: string | null;
  readonly dimensions: number;
  readonly totalItems: number;
  readonly embeddedItems: number;
  readonly pendingItems: number;
  readonly indexStatus: VectorIndexStatus;
  readonly populateRunning: boolean;
  readonly lastPass: EmbeddingRunResult | null;
  readonly lastPassFinishedAt: string | null;
}

export interface PopulateEmbeddingsStarted {
  readonly scope: EmbeddingScope;
  readonly model: string;
  readonly pendingItems: number;
}

export interface SemanticSearchQuery {
  readonly query: string;
  readonly limit: number;
  readonly sourceId: string | null;
  readonly includeHidden: boolean;
}

export interface SemanticSearchMatch {
  readonly contentItemId: string;
  readonly title: string;
  readonly sourceId: string;
  readonly sourceName: string | null;
  readonly contentDate: string;
  readonly mediaType: 'VIDEO' | 'AUDIO' | 'NONE';
  readonly visibility: 'VISIBLE' | 'HIDDEN';
  readonly score: number;
  readonly descriptionSnippet: string | null;
}

export interface SemanticSearchResult {
  readonly query: string;
  readonly model: string;
  readonly tookMs: number;
  readonly results: readonly SemanticSearchMatch[];
}

export const MAX_QUERY_LENGTH = 500;
export const LIMIT_OPTIONS = [10, 25, 50] as const;
