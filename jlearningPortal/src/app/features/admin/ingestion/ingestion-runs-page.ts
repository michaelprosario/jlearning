import { DatePipe } from '@angular/common';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PageResult, firstMessage, totalPages } from '../../../core/api/api.models';
import { IngestionApi } from './ingestion.api';
import { IngestionRunSummary, TRIGGER_LABELS } from './ingestion.models';
import { RunStatusBadge } from './run-status-badge';

/** How often the list refreshes while a run is in progress. */
export const POLL_INTERVAL_MS = 5000;

/** ADM-03: run ingestion now and see the history of runs. */
@Component({
  selector: 'app-ingestion-runs-page',
  imports: [DatePipe, RouterLink, RunStatusBadge],
  templateUrl: './ingestion-runs-page.html',
})
export class IngestionRunsPage {
  private readonly api = inject(IngestionApi);

  protected readonly triggerLabels = TRIGGER_LABELS;
  protected readonly page = signal<PageResult<IngestionRunSummary> | null>(null);
  protected readonly loading = signal(false);
  protected readonly starting = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly notice = signal<string | null>(null);

  protected readonly pageCount = computed(() => {
    const current = this.page();
    return current ? totalPages(current) : 0;
  });
  protected readonly anyRunning = computed(
    () => this.page()?.items.some((r) => r.status === 'RUNNING') ?? false,
  );

  private pollTimer: ReturnType<typeof setTimeout> | null = null;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.stopPolling());
    void this.load(0);
  }

  protected async runNow(): Promise<void> {
    this.starting.set(true);
    this.error.set(null);
    this.notice.set(null);
    const result = await this.api.trigger();
    this.starting.set(false);
    if (!result.success) {
      this.error.set(firstMessage(result, 'Ingestion could not be started.'));
      return;
    }
    this.notice.set(firstMessage(result, 'Ingestion started.'));
    await this.load(0);
  }

  protected async load(pageIndex: number): Promise<void> {
    this.stopPolling();
    this.loading.set(true);
    const result = await this.api.runs(pageIndex);
    this.loading.set(false);
    if (result.success && result.data) {
      this.page.set(result.data);
      this.error.set(null);
    } else {
      this.error.set(firstMessage(result, 'Could not load the run history.'));
    }
    if (this.anyRunning()) {
      this.pollTimer = setTimeout(() => void this.load(this.page()?.page ?? 0), POLL_INTERVAL_MS);
    }
  }

  protected scopeLabel(run: IngestionRunSummary): string {
    return run.scopeSourceName ?? (run.scopeSourceId ? 'One source' : 'All active sources');
  }

  private stopPolling(): void {
    if (this.pollTimer !== null) {
      clearTimeout(this.pollTimer);
      this.pollTimer = null;
    }
  }
}
