import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { FormField, form } from '@angular/forms/signals';
import { RouterLink } from '@angular/router';
import { FieldError, firstMessage } from '../../../core/api/api.models';
import { ContentSourcesApi } from '../content-sources/content-sources.api';
import { EMBEDDING_SKIP_LABELS } from '../ingestion/ingestion.models';
import { SemanticSearchApi } from './semantic-search.api';
import {
  EmbeddingScope,
  EmbeddingStatus,
  INDEX_STATUS_LABELS,
  LIMIT_OPTIONS,
  MAX_QUERY_LENGTH,
  SemanticSearchResult,
} from './semantic-search.models';

/** How often the status card refreshes while a populate is running. */
export const STATUS_POLL_MS = 3000;

interface SearchModel {
  query: string;
  sourceId: string;
  limit: string;
  includeHidden: boolean;
}

/**
 * ADM-06: shows how many content items have embeddings, lets an admin populate the missing ones,
 * and lets them try semantic search and see each match's similarity score.
 */
@Component({
  selector: 'app-semantic-search-page',
  imports: [DatePipe, DecimalPipe, FormField, RouterLink],
  templateUrl: './semantic-search-page.html',
})
export class SemanticSearchPage {
  private readonly api = inject(SemanticSearchApi);
  private readonly sourcesApi = inject(ContentSourcesApi);

  protected readonly indexLabels = INDEX_STATUS_LABELS;
  protected readonly skipLabels = EMBEDDING_SKIP_LABELS;
  protected readonly limits = LIMIT_OPTIONS;
  protected readonly maxQueryLength = MAX_QUERY_LENGTH;

  protected readonly status = signal<EmbeddingStatus | null>(null);
  protected readonly statusError = signal<string | null>(null);
  protected readonly populateScope = signal<EmbeddingScope>('PENDING');
  protected readonly starting = signal(false);
  protected readonly notice = signal<string | null>(null);
  protected readonly populateError = signal<string | null>(null);

  protected readonly model = signal<SearchModel>({
    query: '',
    sourceId: '',
    limit: '10',
    includeHidden: false,
  });
  protected readonly searchForm = form(this.model);
  protected readonly sources = signal<readonly { id: string; name: string }[]>([]);
  protected readonly searching = signal(false);
  protected readonly result = signal<SemanticSearchResult | null>(null);
  protected readonly searchError = signal<string | null>(null);
  protected readonly fieldErrors = signal<readonly FieldError[]>([]);

  protected readonly coverage = computed(() => {
    const s = this.status();
    return s && s.totalItems > 0 ? Math.round((s.embeddedItems / s.totalItems) * 100) : 0;
  });
  protected readonly canSearch = computed(() => {
    const s = this.status();
    return !!s && s.enabled && (s.indexStatus === 'READY' || s.indexStatus === 'NOT_APPLICABLE');
  });

  private pollTimer: ReturnType<typeof setTimeout> | null = null;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.stopPolling());
    void this.loadStatus();
    void this.loadSources();
  }

  protected fieldError(field: string): string | null {
    return this.fieldErrors().find((e) => e.field === field)?.message ?? null;
  }

  protected setScope(event: Event): void {
    this.populateScope.set((event.target as HTMLSelectElement).value === 'ALL' ? 'ALL' : 'PENDING');
  }

  protected async populate(): Promise<void> {
    this.starting.set(true);
    this.notice.set(null);
    this.populateError.set(null);
    const result = await this.api.populate(this.populateScope());
    this.starting.set(false);
    if (!result.success) {
      this.populateError.set(firstMessage(result, 'Embedding could not be started.'));
      return;
    }
    this.notice.set(firstMessage(result, 'Embedding started.'));
    await this.loadStatus();
  }

  protected async onSearch(event: Event): Promise<void> {
    event.preventDefault();
    const m = this.model();
    const query = m.query.trim();
    this.fieldErrors.set([]);
    this.searchError.set(null);
    if (!query) {
      this.fieldErrors.set([{ field: 'query', message: 'Enter something to search for.' }]);
      return;
    }
    if (query.length > MAX_QUERY_LENGTH) {
      this.fieldErrors.set([
        { field: 'query', message: `Use at most ${MAX_QUERY_LENGTH} characters.` },
      ]);
      return;
    }
    this.searching.set(true);
    const result = await this.api.search({
      query,
      limit: Number(m.limit) || 10,
      sourceId: m.sourceId || null,
      includeHidden: m.includeHidden,
    });
    this.searching.set(false);
    if (result.success && result.data) {
      this.result.set(result.data);
    } else {
      this.result.set(null);
      this.fieldErrors.set(result.validationErrors);
      this.searchError.set(firstMessage(result, 'The search failed.'));
    }
  }

  protected async loadStatus(): Promise<void> {
    this.stopPolling();
    const result = await this.api.status();
    if (result.success && result.data) {
      this.status.set(result.data);
      this.statusError.set(null);
      if (result.data.populateRunning) {
        this.pollTimer = setTimeout(() => void this.loadStatus(), STATUS_POLL_MS);
      }
    } else {
      this.statusError.set(firstMessage(result, 'Could not load the embedding status.'));
    }
  }

  private async loadSources(): Promise<void> {
    const result = await this.sourcesApi.search({ pageSize: 100 });
    if (result.success && result.data) {
      this.sources.set(result.data.items.map((s) => ({ id: s.id, name: s.name })));
    }
  }

  private stopPolling(): void {
    if (this.pollTimer !== null) {
      clearTimeout(this.pollTimer);
      this.pollTimer = null;
    }
  }
}
