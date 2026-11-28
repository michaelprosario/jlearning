import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PageResult, firstMessage } from '../../core/api/api.models';
import { AuthService } from '../../core/auth/auth.service';
import { BookmarkChange, PodcastList, withBookmark } from './podcast-list';
import { PodcastListItem } from './podcast.models';
import { PodcastsApi } from './podcasts.api';

/** LRN-04: the learner's landing view, newest podcasts first. */
@Component({
  selector: 'app-recent-page',
  imports: [PodcastList, RouterLink],
  template: `
    <div class="page-header">
      <h1>Recent podcasts</h1>
      <a class="button" routerLink="/search">Search podcasts</a>
    </div>
    @if (error(); as message) {
      <p class="alert alert--error" role="alert">{{ message }}</p>
    }
    @if (loading() && !page()) {
      <p role="status">Loading recent podcasts…</p>
    } @else if (page(); as result) {
      @if (result.items.length === 0) {
        <div class="empty-state">
          <h2>No podcasts yet</h2>
          <p>New episodes appear here after the next daily import of content sources.</p>
          @if (isAdmin()) {
            <a class="button button--primary" routerLink="/admin/content-sources"
              >Manage content sources</a
            >
          }
        </div>
      } @else {
        <app-podcast-list
          [page]="result"
          label="Recent podcasts, newest first"
          (pageChange)="load($event)"
          (bookmarkChange)="onBookmark($event)"
          (bookmarkFailed)="error.set($event)"
        />
      }
    }
  `,
})
export class RecentPage {
  private readonly api = inject(PodcastsApi);
  protected readonly isAdmin = inject(AuthService).isAdmin;

  protected readonly page = signal<PageResult<PodcastListItem> | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);

  constructor() {
    void this.load(0);
  }

  protected async load(pageIndex: number): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    const result = await this.api.recent(pageIndex);
    this.loading.set(false);
    if (result.success && result.data) {
      this.page.set(result.data);
    } else {
      this.error.set(firstMessage(result, 'Could not load recent podcasts.'));
    }
  }

  protected onBookmark(change: BookmarkChange): void {
    this.error.set(null);
    this.page.update((p) => withBookmark(p, change));
  }
}
