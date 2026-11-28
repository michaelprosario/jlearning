import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { DomSanitizer, SafeResourceUrl } from '@angular/platform-browser';
import { RouterLink } from '@angular/router';
import { firstMessage } from '../../core/api/api.models';
import { BookmarkButton } from './bookmark-button';
import { MEDIA_TYPE_LABELS, PodcastDetails, formatDuration } from './podcast.models';
import { PodcastsApi } from './podcasts.api';

/** Only YouTube's own embed URLs are ever trusted as an iframe source. */
const YOUTUBE_EMBED = /^https:\/\/www\.youtube\.com\/embed\/[A-Za-z0-9_-]{6,32}$/;

/** LRN-08: details of one podcast, with the player that matches its media. */
@Component({
  selector: 'app-podcast-details-page',
  imports: [DatePipe, RouterLink, BookmarkButton],
  templateUrl: './podcast-details-page.html',
})
export class PodcastDetailsPage {
  private readonly api = inject(PodcastsApi);
  private readonly sanitizer = inject(DomSanitizer);

  /** Route parameter. */
  readonly id = input.required<string>();

  protected readonly mediaLabels = MEDIA_TYPE_LABELS;
  protected readonly podcast = signal<PodcastDetails | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly notFound = signal(false);

  protected readonly youtubeSrc = computed<SafeResourceUrl | null>(() => {
    const player = this.podcast()?.player;
    return player?.type === 'YOUTUBE' && player.src && YOUTUBE_EMBED.test(player.src)
      ? this.sanitizer.bypassSecurityTrustResourceUrl(player.src)
      : null;
  });
  protected readonly duration = computed(() =>
    formatDuration(this.podcast()?.durationSeconds ?? null),
  );

  constructor() {
    // Reload when the route moves to another podcast without leaving the page.
    effect(() => void this.load(this.id()));
  }

  protected onBookmark(bookmarked: boolean): void {
    this.error.set(null);
    this.podcast.update((p) => (p ? { ...p, bookmarked } : p));
  }

  private async load(id: string): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    this.notFound.set(false);
    const result = await this.api.details(id);
    this.loading.set(false);
    if (result.success && result.data) {
      this.podcast.set(result.data);
    } else if (result.errorType === 'NOT_FOUND' || result.errorType === 'VALIDATION') {
      this.podcast.set(null);
      this.notFound.set(true);
    } else {
      this.error.set(firstMessage(result, 'Could not load this podcast.'));
    }
  }
}
