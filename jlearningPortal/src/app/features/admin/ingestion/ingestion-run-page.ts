import { DatePipe } from '@angular/common';
import { Component, DestroyRef, OnInit, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { firstMessage } from '../../../core/api/api.models';
import { IngestionApi } from './ingestion.api';
import { POLL_INTERVAL_MS } from './ingestion-runs-page';
import { IngestionRun, TRIGGER_LABELS } from './ingestion.models';
import { RunStatusBadge } from './run-status-badge';

/** ADM-03 run detail: per-source counts, with error messages for failed sources. */
@Component({
  selector: 'app-ingestion-run-page',
  imports: [DatePipe, RouterLink, RunStatusBadge],
  templateUrl: './ingestion-run-page.html',
})
export class IngestionRunPage implements OnInit {
  private readonly api = inject(IngestionApi);

  /** Route parameter. */
  readonly id = input.required<string>();

  protected readonly triggerLabels = TRIGGER_LABELS;
  protected readonly run = signal<IngestionRun | null>(null);
  protected readonly error = signal<string | null>(null);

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

  private async load(): Promise<void> {
    this.pollTimer = null;
    const result = await this.api.runDetails(this.id());
    if (!result.success || !result.data) {
      this.error.set(firstMessage(result, 'Ingestion run not found.'));
      return;
    }
    this.run.set(result.data);
    if (result.data.status === 'RUNNING') {
      this.pollTimer = setTimeout(() => void this.load(), POLL_INTERVAL_MS);
    }
  }
}
