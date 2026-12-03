import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormField, form } from '@angular/forms/signals';
import { Router, RouterLink } from '@angular/router';
import { PageResult, firstMessage, totalPages } from '../../../core/api/api.models';
import { ContentSourcesApi } from '../content-sources/content-sources.api';
import { IngestionApi } from './ingestion.api';
import { IngestionLogTable } from './ingestion-log-table';
import {
  FAILURE_OUTCOMES,
  IngestionLogEntry,
  IngestionLogOutcome,
  IngestionLogQuery,
  IngestionTrigger,
  RUN_SCOPE_LABELS,
  RunScope,
  TRIGGER_LABELS,
} from './ingestion.models';

/** The Outcome filter: one outcome, or every kind of failure. */
type OutcomeFilter = '' | 'ADDED' | 'UPDATED' | 'FAILURES';

interface LogFilterModel {
  outcome: OutcomeFilter;
  sourceId: string;
  trigger: '' | IngestionTrigger;
  scope: '' | RunScope;
  /** `yyyy-mm-dd`, UTC, inclusive. */
  from: string;
  to: string;
}

const EMPTY_FILTERS: LogFilterModel = {
  outcome: '',
  sourceId: '',
  trigger: '',
  scope: '',
  from: '',
  to: '',
};

const DATE = /^\d{4}-\d{2}-\d{2}$/;

function oneOf<T extends string>(value: string | undefined, allowed: readonly T[]): T | '' {
  return allowed.includes(value as T) ? (value as T) : '';
}

/** The day after `yyyy-mm-dd`, as an ISO instant, so the "to" day is included. */
function dayAfter(date: string): string {
  const next = new Date(`${date}T00:00:00Z`);
  next.setUTCDate(next.getUTCDate() + 1);
  return next.toISOString();
}

/**
 * ADM-05: every content item ingestion added, updated or failed to ingest, and every source whose
 * feed failed, newest first. Filters live in the URL so links ("log for this source") and the back
 * button work.
 */
@Component({
  selector: 'app-ingestion-log-page',
  imports: [FormField, RouterLink, IngestionLogTable],
  templateUrl: './ingestion-log-page.html',
})
export class IngestionLogPage implements OnInit {
  private readonly api = inject(IngestionApi);
  private readonly sourcesApi = inject(ContentSourcesApi);
  private readonly router = inject(Router);

  /** Query string, bound by the router. */
  readonly outcome = input<string>();
  readonly sourceId = input<string>();
  readonly trigger = input<string>();
  readonly scope = input<string>();
  readonly from = input<string>();
  readonly to = input<string>();

  protected readonly triggers = Object.entries(TRIGGER_LABELS) as [IngestionTrigger, string][];
  protected readonly scopes = Object.entries(RUN_SCOPE_LABELS) as [RunScope, string][];

  protected readonly model = signal<LogFilterModel>({ ...EMPTY_FILTERS });
  protected readonly filterForm = form(this.model);

  protected readonly sources = signal<readonly { id: string; name: string }[]>([]);
  protected readonly page = signal<PageResult<IngestionLogEntry> | null>(null);
  protected readonly loading = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly pageCount = computed(() => {
    const current = this.page();
    return current ? totalPages(current) : 0;
  });

  ngOnInit(): Promise<void> {
    this.model.set({
      outcome: oneOf(this.outcome(), ['ADDED', 'UPDATED', 'FAILURES'] as const),
      sourceId: this.sourceId() ?? '',
      trigger: oneOf(this.trigger(), ['SCHEDULED', 'MANUAL', 'SOURCE_ADDED'] as const),
      scope: oneOf(this.scope(), ['SINGLE_SOURCE', 'ALL_SOURCES'] as const),
      from: DATE.test(this.from() ?? '') ? this.from()! : '',
      to: DATE.test(this.to() ?? '') ? this.to()! : '',
    });
    void this.loadSources();
    return this.load(0);
  }

  protected async onSearch(event: Event): Promise<void> {
    event.preventDefault();
    await this.syncUrl();
    await this.load(0);
  }

  protected async clearFilters(): Promise<void> {
    this.model.set({ ...EMPTY_FILTERS });
    await this.syncUrl();
    await this.load(0);
  }

  protected async load(pageIndex: number): Promise<void> {
    this.loading.set(true);
    this.error.set(null);
    const result = await this.api.searchLog({ ...this.query(), page: pageIndex });
    this.loading.set(false);
    if (result.success && result.data) {
      this.page.set(result.data);
    } else {
      this.error.set(
        result.validationErrors[0]?.message ??
          firstMessage(result, 'Could not load the ingestion log.'),
      );
    }
  }

  private query(): IngestionLogQuery {
    const m = this.model();
    const outcomes: readonly IngestionLogOutcome[] | undefined =
      m.outcome === 'FAILURES' ? FAILURE_OUTCOMES : m.outcome ? [m.outcome] : undefined;
    return {
      outcomes,
      sourceId: m.sourceId || undefined,
      trigger: m.trigger || undefined,
      runScope: m.scope || undefined,
      from: m.from ? `${m.from}T00:00:00.000Z` : undefined,
      to: m.to ? dayAfter(m.to) : undefined,
    };
  }

  private async syncUrl(): Promise<void> {
    const m = this.model();
    await this.router.navigate([], {
      queryParams: {
        outcome: m.outcome || null,
        sourceId: m.sourceId || null,
        trigger: m.trigger || null,
        scope: m.scope || null,
        from: m.from || null,
        to: m.to || null,
      },
      replaceUrl: true,
    });
  }

  /** Options for the Source filter (the first 100 sources by name). */
  private async loadSources(): Promise<void> {
    const result = await this.sourcesApi.search({ pageSize: 100 });
    if (result.success && result.data) {
      this.sources.set(result.data.items.map((s) => ({ id: s.id, name: s.name })));
    }
  }
}
