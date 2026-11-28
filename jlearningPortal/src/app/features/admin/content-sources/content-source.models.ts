export type SourceType = 'YOUTUBE_CHANNEL' | 'YOUTUBE_PLAYLIST' | 'RSS' | 'ATOM';
export type SourceStatus = 'ACTIVE' | 'INACTIVE';
export type LastResult = 'SUCCEEDED' | 'NOT_MODIFIED' | 'FAILED';

export const SOURCE_TYPE_LABELS: Record<SourceType, string> = {
  YOUTUBE_CHANNEL: 'YouTube channel',
  YOUTUBE_PLAYLIST: 'YouTube playlist',
  RSS: 'RSS feed',
  ATOM: 'Atom feed',
};

export const LAST_RESULT_LABELS: Record<LastResult, string> = {
  SUCCEEDED: 'Succeeded',
  NOT_MODIFIED: 'Not modified',
  FAILED: 'Failed',
};

export const SOURCE_TYPES = Object.keys(SOURCE_TYPE_LABELS) as SourceType[];

export interface ContentSource {
  readonly id: string;
  readonly name: string;
  readonly description: string | null;
  readonly sourceType: SourceType;
  readonly feedLocator: string;
  readonly resolvedFeedUrl: string;
  readonly status: SourceStatus;
  readonly ingestionEnabled: boolean;
  readonly unhealthy: boolean;
  readonly lastIngestionAt: string | null;
  readonly lastIngestionResult: LastResult | null;
  readonly lastIngestionError: string | null;
  readonly consecutiveFailures: number;
  readonly itemCount: number;
  readonly createdAt: string;
  readonly updatedAt: string;
}

export interface FeedEntryPreview {
  readonly title: string | null;
  readonly publishedAt: string | null;
  readonly link: string | null;
}

export interface ValidatedFeed {
  readonly sourceType: SourceType;
  readonly typeDetected: boolean;
  readonly feedLocator: { readonly value: string; readonly resolvedFeedUrl: string };
  readonly feedTitle: string | null;
  readonly feedDescription: string | null;
  readonly recentEntries: readonly FeedEntryPreview[];
}

export interface SearchContentSourcesQuery {
  readonly keyword?: string;
  readonly sourceType?: SourceType | '';
  readonly status?: SourceStatus | '';
  readonly page?: number;
  readonly pageSize?: number;
}

/** Shared by add and update. `sourceType` is empty when `autoDetectType` is true. */
export interface ContentSourceInput {
  readonly name: string;
  readonly description: string;
  readonly sourceType: SourceType | '';
  readonly feedLocator: string;
  readonly ingestionEnabled: boolean;
  readonly autoDetectType: boolean;
}
