import { DatePipe } from '@angular/common';
import { Component, DestroyRef, OnInit, computed, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { PageResult, firstMessage, totalPages } from '../../../core/api/api.models';
import { IngestionApi } from './ingestion.api';
import { POLL_INTERVAL_MS } from './ingestion-runs-page';
import { IngestionLogTable } from './ingestion-log-table';
import {
  EMBEDDING_SKIP_LABELS,
  FAILURE_OUTCOMES,
  IngestionLogEntry,
  IngestionRun,
  TRIGGER_LABELS,
} from './ingestion.models';
import { RunStatusBadge } from './run-status-badge';

/**
 * ADM-03 run detail: per-source counts, with error messages for failed sources, and (ADM-05) the
 * run's item log, with a Failures only toggle. Both refresh while the run is in progress.
 */
@Component({
  selector: 'app-ingestion-run-page',
  imports: [DatePipe, RouterLink, RunStatusBadge, IngestionLogTable],
  templateUrl: './ingestion-run-page.html',
})
export class IngestionRunPage implements OnInit {
  private readonly api = inject(IngestionApi);

  /** Route parameter. */
  readonly id = input.required<string>();

  protected readonly triggerLabels = TRIGGER_LABELS;
  protected readonly embeddingSkipLabels = EMBEDDING_SKIP_LABELS;
  protected readonly run = signal<IngestionRun | null>(null);
  protected readonly error = signal<string | null>(null);

  protected readonly log = signal<PageResult<IngestionLogEntry> | null>(null);
  protected readonly logError = signal<string | null>(null);
  protected readonly failuresOnly = signal(false);
  protected readonly logPageCount = computed(() => {
    const current = this.log();
    return current ? totalPages(current) : 0;
  });

  private pollTimer: ReturnType<typeof setTimeout> | null = null;

  constructor() {
    inject(DestroyRef).onDestroy(() => {
      if (this.pollTimer !== null) {
        clearTimeout(this.pollTimer);
      }
    });
  }

  ngOnInit(): Promise<void> {
    return this.load();
  }

  protected seconds(ms: number): string {
    return (ms / 1000).toFixed(1);
  }

  protected async toggleFailuresOnly(event: Event): Promise<void> {
    this.failuresOnly.set((event.target as HTMLInputElement).checked);
    await this.loadLog(0);
  }

  protected async loadLog(pageIndex: number): Promise<void> {
    const result = await this.api.searchLog({
      runId: this.id(),
      outcomes: this.failuresOnly() ? FAILURE_OUTCOMES : undefined,
      page: pageIndex,
    });
    if (result.success && result.data) {
      this.log.set(result.data);
      this.logError.set(null);
    } else {
      this.logError.set(firstMessage(result, 'Could not load the item log.'));
    }
  }

  private async load(): Promise<void> {
    this.pollTimer = null;
    const result = await this.api.runDetails(this.id());
    if (!result.success || !result.data) {
      this.error.set(firstMessage(result, 'Ingestion run not found.'));
      return;
    }
    this.run.set(result.data);
    if (result.data.itemLogAvailable) {
      await this.loadLog(this.log()?.page ?? 0);
    }
    if (result.data.status === 'RUNNING') {
      this.pollTimer = setTimeout(() => void this.load(), POLL_INTERVAL_MS);
    }
  }
}
