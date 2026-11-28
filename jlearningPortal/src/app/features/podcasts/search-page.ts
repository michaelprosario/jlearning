import { Component, OnInit, inject, input, signal } from '@angular/core';
import { FormField, form, maxLength } from '@angular/forms/signals';
import { Router } from '@angular/router';
import { PageResult, firstMessage } from '../../core/api/api.models';
import { BookmarkChange, PodcastList, withBookmark } from './podcast-list';
import { PodcastListItem } from './podcast.models';
import { PodcastsApi } from './podcasts.api';

/** Matches the server's limit. */
const MAX_KEYWORD_LENGTH = 200;

interface SearchModel {
  keyword: string;
  mediaType: '' | 'VIDEO' | 'AUDIO';
}

/**
 * LRN-03: keyword search over title, description, source name and tags, most relevant first. The
 * search lives in the URL (`?q=…&media=…&sourceId=…`) so it survives reloads and the back button.
 */
@Component({
  selector: 'app-search-page',
  imports: [FormField, PodcastList],
  templateUrl: './search-page.html',
})
export class SearchPage implements OnInit {
  private readonly api = inject(PodcastsApi);
  private readonly router = inject(Router);

  /** Query string, bound by the router. */
  readonly q = input<string>();
  readonly media = input<string>();
  readonly sourceId = input<string>();
  /** Display name for the source filter, passed by links from a details page. */
  readonly source = input<string>();

  protected readonly model = signal<SearchModel>({ keyword: '', mediaType: '' });
  protected readonly searchForm = form(this.model, (path) => {
    maxLength(path.keyword, MAX_KEYWORD_LENGTH, { message: 'Use at most 200 characters.' });
  });

  protected readonly page = signal<PageResult<PodcastListItem> | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly emptyMessage = signal<string | null>(null);

  ngOnInit(): Promise<void> | void {
    const media = this.media();
    this.model.set({
      keyword: this.q() ?? '',
      mediaType: media === 'VIDEO' || media === 'AUDIO' ? media : '',
    });
    if (this.model().keyword.trim() || this.sourceId()) {
      return this.load(0);
    }
  }

  protected async onSearch(event: Event): Promise<void> {
    event.preventDefault();
    const { keyword, mediaType } = this.model();
    await this.router.navigate([], {
      queryParams: { q: keyword.trim() || null, media: mediaType || null },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
    await this.load(0);
  }

  protected async clearSource(): Promise<void> {
    await this.router.navigate([], {
      queryParams: { sourceId: null, source: null },
      queryParamsHandling: 'merge',
      replaceUrl: true,
    });
    if (this.model().keyword.trim()) {
      await this.load(0);
    } else {
      this.page.set(null);
    }
  }

  protected async load(pageIndex: number): Promise<void> {
    const { keyword, mediaType } = this.model();
    this.loading.set(true);
    this.error.set(null);
    const result = await this.api.search({
      keyword: keyword.trim() || undefined,
      mediaType: mediaType || undefined,
      sourceId: this.sourceId() || undefined,
      page: pageIndex,
    });
    this.loading.set(false);
    if (result.success && result.data) {
      this.page.set(result.data);
      this.emptyMessage.set(result.messages[0] ?? null);
    } else {
      this.error.set(
        result.validationErrors[0]?.message ?? firstMessage(result, 'The search could not be run.'),
      );
    }
  }

  protected onBookmark(change: BookmarkChange): void {
    this.error.set(null);
    this.page.update((p) => withBookmark(p, change));
  }
}
