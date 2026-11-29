import { SourceType } from '../admin/content-sources/content-source.models';

/** Mirrors the backend LearnerSourceView: what a learner sees of an active content source. */
export interface LearnerSource {
  readonly id: string;
  readonly name: string;
  readonly description: string | null;
  readonly sourceType: SourceType;
  readonly itemCount: number;
}

export interface SearchSourcesQuery {
  readonly keyword?: string;
  readonly page?: number;
  readonly pageSize?: number;
}

/** Learner-facing labels: "YouTube channel", "Podcast feed" and so on. */
export const LEARNER_SOURCE_TYPE_LABELS: Record<SourceType, string> = {
  YOUTUBE_CHANNEL: 'YouTube channel',
  YOUTUBE_PLAYLIST: 'YouTube playlist',
  RSS: 'Podcast feed',
  ATOM: 'Atom feed',
};

/** "1 episode" or "12 episodes". */
export function episodeCount(count: number): string {
  return `${count} ${count === 1 ? 'episode' : 'episodes'}`;
}
