import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormField, form, maxLength } from '@angular/forms/signals';
import { Router, RouterLink } from '@angular/router';
import { PageResult, firstMessage, totalPages } from '../../core/api/api.models';
import { LEARNER_SOURCE_TYPE_LABELS, LearnerSource, episodeCount } from './source.models';
import { SourcesApi } from './sources.api';

/** Matches the server's limit. */
const MAX_KEYWORD_LENGTH = 200;

/**
 * As a learner, I can explore the list of content sources. Only active sources are listed, by
 * name. The filter lives in the URL (`?q=…`) so it survives reloads and the back button.
 */
@Component({
  selector: 'app-sources-page',
  imports: [FormField, RouterLink],
  template: `
    <h1>Content sources</h1>
    <p class="field-hint">The channels and feeds that podcasts on this site come from.</p>

    <form
      class="filters"
      role="search"
      aria-label="Filter content sources"
      (submit)="onFilter($event)"
    >
      <div class="field filters__keyword">
        <label for="sources-keyword">Name or description</label>
        <input id="sources-keyword" type="search" [formField]="filterForm.keyword" />
      </div>
      <div class="filters__actions">
        <button class="button button--primary" type="submit" [disabled]="loading()">Filter</button>
      </div>
    </form>

    @if (error(); as message) {
      <p class="alert alert--error" role="alert">{{ message }}</p>
    }

    @if (loading() && !page()) {
      <p role="status">Loading content sources…</p>
    } @else if (page(); as result) {
      @if (result.items.length === 0) {
        <div class="empty-state">
          <h2>No content sources found</h2>
          <p>
            {{
              model().keyword.trim()
                ? 'Try a shorter or different name.'
                : 'Sources appear here once an admin adds them.'
            }}
          </p>
        </div>
      } @else {
        <ul class="podcast-list" aria-label="Content sources, by name">
          @for (s of result.items; track s.id) {
            <li class="podcast-row source-row">
              <div class="podcast-row__main">
                <h2 class="podcast-row__title">
                  <a [routerLink]="['/sources', s.id]">{{ s.name }}</a>
                </h2>
                <p class="podcast-row__meta">
                  <span class="media-badge">{{ typeLabels[s.sourceType] }}</span>
                  <span>{{ count(s.itemCount) }}</span>
                </p>
                @if (s.description) {
                  <p class="source-row__description">{{ s.description }}</p>
                }
              </div>
              <div class="podcast-row__actions">
                <a
                  class="button button--small"
                  [routerLink]="['/sources', s.id]"
                  [attr.aria-label]="'Explore ' + s.name"
                  >Explore</a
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
              [disabled]="result.page === 0"
              (click)="load(result.page - 1)"
            >
              Previous
            </button>
            <span>Page {{ result.page + 1 }} of {{ pageCount() }}</span>
            <button
              class="button"
              type="button"
              [disabled]="result.page + 1 >= pageCount()"
              (click)="load(result.page + 1)"
            >
              Next
            </button>
          </nav>
        }
      }
    }
  `,
})
export class SourcesPage implements OnInit {
  private readonly api = inject(SourcesApi);
  private readonly router = inject(Router);

  /** Query string, bound by the router. */
  readonly q = input<string>();

  protected readonly model = signal({ keyword: '' });
  protected readonly filterForm = form(this.model, (path) => {
    maxLength(path.keyword, MAX_KEYWORD_LENGTH, { message: 'Use at most 200 characters.' });
  });

  protected readonly page = signal<PageResult<LearnerSource> | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly pageCount = computed(() => {
    const p = this.page();
    return p ? totalPages(p) : 0;
  });

  protected readonly typeLabels = LEARNER_SOURCE_TYPE_LABELS;
  protected readonly count = episodeCount;

  ngOnInit(): Promise<void> {
    this.model.set({ keyword: this.q() ?? '' });
    return this.load(0);
  }

  protected async onFilter(event: Event): Promise<void> {
    event.preventDefault();
    await this.router.navigate([], {
      queryParams: { q: this.model().keyword.trim() || null },
      replaceUrl: true,
    });
    await this.load(0);
  }

  protected async load(pageIndex: number): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    const result = await this.api.search({
      keyword: this.model().keyword.trim() || undefined,
      page: pageIndex,
    });
    this.loading.set(false);
    if (result.success && result.data) {
      this.page.set(result.data);
    } else {
      this.error.set(
        result.validationErrors[0]?.message ??
          firstMessage(result, 'Could not load content sources.'),
      );
    }
  }
}
