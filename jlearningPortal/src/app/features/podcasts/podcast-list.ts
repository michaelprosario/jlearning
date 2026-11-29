import { DatePipe } from '@angular/common';
import { Component, computed, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PageResult, totalPages } from '../../core/api/api.models';
import { BookmarkButton } from './bookmark-button';
import { MEDIA_TYPE_LABELS, PodcastListItem, formatDuration } from './podcast.models';

export interface BookmarkChange {
  readonly item: PodcastListItem;
  readonly bookmarked: boolean;
}

/**
 * The "common list item" rows used by Recent, Search and Bookmarks: title, source, date, media
 * type, a bookmark toggle and an "Explore details" link, with a pager.
 */
@Component({
  selector: 'app-podcast-list',
  imports: [DatePipe, RouterLink, BookmarkButton],
  template: `
    <ul class="podcast-list" [attr.aria-label]="label()">
      @for (item of page().items; track item.id) {
        <li class="podcast-row">
          <div class="podcast-row__main">
            <h2 class="podcast-row__title">
              <a [routerLink]="['/podcasts', item.id]">{{ item.title }}</a>
            </h2>
            <p class="podcast-row__meta">
              <span class="media-badge" [attr.data-media]="item.mediaType">{{
                mediaLabels[item.mediaType]
              }}</span>
              @if (item.sourceName) {
                <a [routerLink]="['/sources', item.sourceId]">{{ item.sourceName }}</a>
              }
              <time [attr.datetime]="item.contentDate">{{
                item.contentDate | date: 'mediumDate'
              }}</time>
              @if (duration(item); as d) {
                <span>{{ d }}</span>
              }
            </p>
          </div>
          <div class="podcast-row__actions">
            <app-bookmark-button
              [podcastId]="item.id"
              [title]="item.title"
              [bookmarked]="item.bookmarked"
              (changed)="bookmarkChange.emit({ item, bookmarked: $event })"
              (failed)="bookmarkFailed.emit($event)"
            />
            <a
              class="button button--small"
              [routerLink]="['/podcasts', item.id]"
              [attr.aria-label]="'Explore details of ' + item.title"
              >Explore details</a
            >
          </div>
        </li>
      }
    </ul>
    @if (pageCount() > 1) {
      <nav class="pager" aria-label="Pagination">
        <button
          class="button"
          type="button"
          [disabled]="page().page === 0"
          (click)="pageChange.emit(page().page - 1)"
        >
          Previous
        </button>
        <span>Page {{ page().page + 1 }} of {{ pageCount() }}</span>
        <button
          class="button"
          type="button"
          [disabled]="page().page + 1 >= pageCount()"
          (click)="pageChange.emit(page().page + 1)"
        >
          Next
        </button>
      </nav>
    }
  `,
})
export class PodcastList {
  readonly page = input.required<PageResult<PodcastListItem>>();
  readonly label = input.required<string>();

  readonly pageChange = output<number>();
  readonly bookmarkChange = output<BookmarkChange>();
  readonly bookmarkFailed = output<string>();

  protected readonly mediaLabels = MEDIA_TYPE_LABELS;
  protected readonly pageCount = computed(() => totalPages(this.page()));

  protected duration(item: PodcastListItem): string | null {
    return formatDuration(item.durationSeconds);
  }
}

/** Returns the page with one item's bookmark state replaced. */
export function withBookmark(
  page: PageResult<PodcastListItem> | null,
  change: BookmarkChange,
): PageResult<PodcastListItem> | null {
  return page
    ? {
        ...page,
        items: page.items.map((i) =>
          i.id === change.item.id ? { ...i, bookmarked: change.bookmarked } : i,
        ),
      }
    : page;
}
