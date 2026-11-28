import { Component, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PageResult, firstMessage } from '../../core/api/api.models';
import { BookmarkChange, PodcastList, withBookmark } from './podcast-list';
import { PodcastListItem } from './podcast.models';
import { PodcastsApi } from './podcasts.api';

/** LRN-07: my bookmarks, most recently bookmarked first. */
@Component({
  selector: 'app-bookmarks-page',
  imports: [PodcastList, RouterLink],
  template: `
    <h1>My bookmarks</h1>
    <div aria-live="polite">
      @if (notice(); as message) {
        <p class="alert alert--success" role="status">{{ message }}</p>
      }
    </div>
    @if (error(); as message) {
      <p class="alert alert--error" role="alert">{{ message }}</p>
    }
    @if (loading() && !page()) {
      <p role="status">Loading your bookmarks…</p>
    } @else if (page(); as result) {
      @if (result.items.length === 0) {
        <div class="empty-state">
          <h2>No bookmarks yet</h2>
          <p>Bookmark podcasts you want to come back to, and they'll be listed here.</p>
          <a class="button button--primary" routerLink="/">Browse recent podcasts</a>
        </div>
      } @else {
        <app-podcast-list
          [page]="result"
          label="Bookmarked podcasts, most recently bookmarked first"
          (pageChange)="load($event)"
          (bookmarkChange)="onBookmark($event)"
          (bookmarkFailed)="error.set($event)"
        />
      }
    }
  `,
})
export class BookmarksPage {
  private readonly api = inject(PodcastsApi);

  protected readonly page = signal<PageResult<PodcastListItem> | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);

  constructor() {
    void this.load(0);
  }

  protected async load(pageIndex: number): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    const result = await this.api.myBookmarks(pageIndex);
    this.loading.set(false);
    if (result.success && result.data) {
      this.page.set(result.data);
    } else {
      this.error.set(firstMessage(result, 'Could not load your bookmarks.'));
    }
  }

  /** Removing a bookmark takes the item off the list; the page is reloaded so counts stay right. */
  protected async onBookmark(change: BookmarkChange): Promise<void> {
    this.error.set(null);
    if (change.bookmarked) {
      this.page.update((p) => withBookmark(p, change));
      return;
    }
    this.notice.set(`Removed “${change.item.title}” from your bookmarks.`);
    const current = this.page();
    const stayOnPage =
      current && current.items.length > 1 ? current.page : Math.max(0, (current?.page ?? 0) - 1);
    await this.load(stayOnPage);
  }
}
