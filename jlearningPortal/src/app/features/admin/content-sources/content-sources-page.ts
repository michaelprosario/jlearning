import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormField, form } from '@angular/forms/signals';
import { RouterLink } from '@angular/router';
import { PageResult, firstMessage, totalPages } from '../../../core/api/api.models';
import {
  ContentSource,
  SOURCE_TYPES,
  SOURCE_TYPE_LABELS,
  SourceStatus,
  SourceType,
} from './content-source.models';
import { ContentSourcesApi } from './content-sources.api';

interface Filters {
  keyword: string;
  sourceType: SourceType | '';
  status: SourceStatus | '';
}

/** ADM-01 list and search: every source, including inactive ones, with ingestion health. */
@Component({
  selector: 'app-content-sources-page',
  imports: [DatePipe, FormField, RouterLink],
  templateUrl: './content-sources-page.html',
})
export class ContentSourcesPage {
  private readonly api = inject(ContentSourcesApi);

  protected readonly typeLabels = SOURCE_TYPE_LABELS;
  protected readonly types = SOURCE_TYPES;

  protected readonly filters = signal<Filters>({ keyword: '', sourceType: '', status: '' });
  protected readonly filterForm = form(this.filters);

  protected readonly page = signal<PageResult<ContentSource> | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);
  protected readonly busyId = signal<string | null>(null);

  protected readonly pageCount = computed(() => {
    const current = this.page();
    return current ? totalPages(current) : 0;
  });

  constructor() {
    void this.load(0);
  }

  protected async onSearch(event: Event): Promise<void> {
    event.preventDefault();
    await this.load(0);
  }

  protected async clearFilters(): Promise<void> {
    this.filters.set({ keyword: '', sourceType: '', status: '' });
    await this.load(0);
  }

  protected async load(pageIndex: number): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    const result = await this.api.search({ ...this.filters(), page: pageIndex });
    this.loading.set(false);
    if (result.success && result.data) {
      this.page.set(result.data);
    } else {
      this.error.set(firstMessage(result, 'Could not load content sources.'));
    }
  }

  protected async toggleActive(source: ContentSource): Promise<void> {
    const result = await this.run(source, () =>
      source.status === 'ACTIVE' ? this.api.deactivate(source.id) : this.api.reactivate(source.id),
    );
    if (result) {
      this.notice.set(
        `${result.name} is now ${result.status === 'ACTIVE' ? 'active' : 'inactive'}.`,
      );
    }
  }

  protected async toggleIngestion(source: ContentSource): Promise<void> {
    const result = await this.run(source, () =>
      this.api.setIngestionEnabled(source.id, !source.ingestionEnabled),
    );
    if (result) {
      this.notice.set(
        `Ingestion ${result.ingestionEnabled ? 'resumed' : 'paused'} for ${result.name}.`,
      );
    }
  }

  private async run(
    source: ContentSource,
    action: () => ReturnType<ContentSourcesApi['get']>,
  ): Promise<ContentSource | null> {
    this.busyId.set(source.id);
    this.notice.set(null);
    this.error.set(null);
    const result = await action();
    this.busyId.set(null);
    if (!result.success || !result.data) {
      this.error.set(firstMessage(result));
      return null;
    }
    const updated = result.data;
    this.page.update((current) =>
      current
        ? { ...current, items: current.items.map((s) => (s.id === updated.id ? updated : s)) }
        : current,
    );
    return updated;
  }
}
