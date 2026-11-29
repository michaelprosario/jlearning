import { Component, OnInit, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PageResult, firstMessage } from '../../core/api/api.models';
import { BookmarkChange, PodcastList, withBookmark } from '../podcasts/podcast-list';
import { PodcastListItem } from '../podcasts/podcast.models';
import { LEARNER_SOURCE_TYPE_LABELS, LearnerSource, episodeCount } from './source.models';
import { SourcesApi } from './sources.api';

/**
 * As a learner, I can explore a content source: its name and description, then its podcasts as
 * common list items, newest first.
 */
@Component({
  selector: 'app-source-page',
  imports: [PodcastList, RouterLink],
  template: `
    <p class="breadcrumb"><a routerLink="/sources">← Content sources</a></p>

    @if (notFound()) {
      <div class="empty-state">
        <h1>Content source not found</h1>
        <p>It may have been removed, or the link is wrong.</p>
        <a class="button button--primary" routerLink="/sources">Browse content sources</a>
      </div>
    } @else if (source(); as s) {
      <header class="source-header">
        <h1>{{ s.name }}</h1>
        <p class="podcast-row__meta">
          <span class="media-badge">{{ typeLabels[s.sourceType] }}</span>
          <span>{{ count(s.itemCount) }}</span>
        </p>
        @if (s.description) {
          <p class="source-header__description">{{ s.description }}</p>
        }
      </header>

      @if (error(); as message) {
        <p class="alert alert--error" role="alert">{{ message }}</p>
      }

      <h2>Podcasts</h2>
      @if (loadingPodcasts() && !podcasts()) {
        <p role="status">Loading podcasts…</p>
      } @else if (podcasts(); as result) {
        @if (result.items.length === 0) {
          <div class="empty-state">
            <h3>No podcasts yet</h3>
            <p>New episodes from this source appear after the next daily import.</p>
          </div>
        } @else {
          <app-podcast-list
            [page]="result"
            [label]="'Podcasts from ' + s.name + ', newest first'"
            (pageChange)="loadPodcasts($event)"
            (bookmarkChange)="onBookmark($event)"
            (bookmarkFailed)="error.set($event)"
          />
        }
      }
    } @else if (error(); as message) {
      <p class="alert alert--error" role="alert">{{ message }}</p>
    } @else {
      <p role="status">Loading content source…</p>
    }
  `,
})
export class SourcePage implements OnInit {
  private readonly api = inject(SourcesApi);

  /** Route parameter, bound by the router. */
  readonly id = input.required<string>();

  protected readonly source = signal<LearnerSource | null>(null);
  protected readonly podcasts = signal<PageResult<PodcastListItem> | null>(null);
  protected readonly notFound = signal(false);
  protected readonly loadingPodcasts = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly typeLabels = LEARNER_SOURCE_TYPE_LABELS;
  protected readonly count = episodeCount;

  async ngOnInit(): Promise<void> {
    const result = await this.api.details(this.id());
    if (result.success && result.data) {
      this.source.set(result.data);
      await this.loadPodcasts(0);
    } else if (result.errorType === 'NOT_FOUND' || result.errorType === 'VALIDATION') {
      this.notFound.set(true);
    } else {
      this.error.set(firstMessage(result, 'Could not load this content source.'));
    }
  }

  protected async loadPodcasts(pageIndex: number): Promise<void> {
    this.loadingPodcasts.set(true);
    this.error.set(null);
    const result = await this.api.podcasts(this.id(), pageIndex);
    this.loadingPodcasts.set(false);
    if (result.success && result.data) {
      this.podcasts.set(result.data);
    } else {
      this.error.set(firstMessage(result, 'Could not load podcasts from this source.'));
    }
  }

  protected onBookmark(change: BookmarkChange): void {
    this.error.set(null);
    this.podcasts.update((p) => withBookmark(p, change));
  }
}
