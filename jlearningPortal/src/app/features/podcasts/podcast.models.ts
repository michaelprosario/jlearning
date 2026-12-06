/** Mirrors the backend learner read models (LRN-03, LRN-04, LRN-06 to LRN-08). */
export type MediaType = 'VIDEO' | 'AUDIO' | 'NONE';

/** The "common list item" shared by every podcast list. */
export interface PodcastListItem {
  readonly id: string;
  readonly title: string;
  readonly sourceId: string;
  readonly sourceName: string | null;
  readonly contentDate: string;
  readonly mediaType: MediaType;
  readonly thumbnailUrl: string | null;
  readonly durationSeconds: number | null;
  readonly bookmarked: boolean;
}

export type PlayerType = 'YOUTUBE' | 'AUDIO' | 'VIDEO' | 'NONE';

export interface PlayerView {
  readonly type: PlayerType;
  readonly src: string | null;
  readonly mimeType: string | null;
}

export interface PodcastDetails {
  readonly id: string;
  readonly title: string;
  readonly sourceId: string;
  readonly sourceName: string | null;
  readonly contentDate: string;
  /** HTML sanitized by the server during ingestion; Angular sanitizes it again when bound. */
  readonly description: string | null;
  readonly mediaType: MediaType;
  readonly player: PlayerView;
  readonly originalUrl: string | null;
  readonly thumbnailUrl: string | null;
  readonly durationSeconds: number | null;
  readonly tags: readonly string[];
  readonly bookmarked: boolean;
}

export interface BookmarkState {
  readonly podcastId: string;
  readonly bookmarked: boolean;
}

/** LRN-03: match words (the default), or match meaning when the portal config allows it. */
export type SearchMode = 'KEYWORD' | 'SEMANTIC';

export interface SearchPodcastsQuery {
  readonly keyword?: string;
  readonly mode?: SearchMode;
  readonly sourceId?: string;
  readonly mediaType?: Exclude<MediaType, 'NONE'>;
  readonly page?: number;
  readonly pageSize?: number;
}

export const MEDIA_TYPE_LABELS: Record<MediaType, string> = {
  VIDEO: 'Video',
  AUDIO: 'Audio',
  NONE: 'Link',
};

/** "42 min" or "1 h 5 min". */
export function formatDuration(seconds: number | null): string | null {
  if (seconds === null || seconds <= 0) {
    return null;
  }
  const minutes = Math.max(1, Math.round(seconds / 60));
  const hours = Math.floor(minutes / 60);
  const rest = minutes % 60;
  if (hours === 0) {
    return `${minutes} min`;
  }
  return rest === 0 ? `${hours} h` : `${hours} h ${rest} min`;
}
