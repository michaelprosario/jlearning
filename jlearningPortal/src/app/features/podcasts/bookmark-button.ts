import { Component, inject, input, output, signal } from '@angular/core';
import { firstMessage } from '../../core/api/api.models';
import { PodcastsApi } from './podcasts.api';

/**
 * LRN-06 toggle. A real toggle button (`aria-pressed`) whose label names the podcast, so screen
 * reader users hear which item and which state.
 */
@Component({
  selector: 'app-bookmark-button',
  template: `
    <button
      class="button button--small bookmark-button"
      type="button"
      [class.is-bookmarked]="bookmarked()"
      [attr.aria-pressed]="bookmarked()"
      [attr.aria-label]="'Bookmark ' + title()"
      [disabled]="busy()"
      (click)="toggle()"
    >
      <span aria-hidden="true">{{ bookmarked() ? '★' : '☆' }}</span>
      {{ bookmarked() ? 'Bookmarked' : 'Bookmark' }}
    </button>
  `,
})
export class BookmarkButton {
  private readonly api = inject(PodcastsApi);

  readonly podcastId = input.required<string>();
  readonly title = input.required<string>();
  readonly bookmarked = input.required<boolean>();

  /** The new state once the server has saved it. */
  readonly changed = output<boolean>();
  /** A message when the change could not be saved. */
  readonly failed = output<string>();

  protected readonly busy = signal(false);

  protected async toggle(): Promise<void> {
    this.busy.set(true);
    const result = await this.api.setBookmarked(this.podcastId(), !this.bookmarked());
    this.busy.set(false);
    if (result.success && result.data) {
      this.changed.emit(result.data.bookmarked);
    } else {
      this.failed.emit(firstMessage(result, 'The bookmark could not be saved.'));
    }
  }
}
