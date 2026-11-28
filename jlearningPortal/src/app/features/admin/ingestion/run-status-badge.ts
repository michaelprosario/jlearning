import { Component, computed, input } from '@angular/core';
import {
  RUN_STATUS_LABELS,
  RunStatus,
  SOURCE_RUN_STATUS_LABELS,
  SourceRunStatus,
} from './ingestion.models';

/** Status of a run or of one source in a run, as a text badge (never colour alone). */
@Component({
  selector: 'app-run-status-badge',
  template: `<span
    class="badge"
    [class.badge--ok]="tone() === 'ok'"
    [class.badge--danger]="tone() === 'danger'"
    [class.badge--muted]="tone() === 'muted'"
    >{{ label() }}</span
  >`,
})
export class RunStatusBadge {
  readonly status = input.required<RunStatus | SourceRunStatus>();

  protected readonly label = computed(() => {
    const s = this.status();
    return s in RUN_STATUS_LABELS
      ? RUN_STATUS_LABELS[s as RunStatus]
      : SOURCE_RUN_STATUS_LABELS[s as SourceRunStatus];
  });

  protected readonly tone = computed(() => {
    switch (this.status()) {
      case 'SUCCEEDED':
        return 'ok';
      case 'FAILED':
      case 'PARTIALLY_FAILED':
        return 'danger';
      default:
        return 'muted';
    }
  });
}
