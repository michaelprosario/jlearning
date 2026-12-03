import { Component, computed, input } from '@angular/core';
import { IngestionLogOutcome, LOG_OUTCOME_LABELS } from './ingestion.models';

/** Outcome of one ingestion log entry, as a text badge (never colour alone). */
@Component({
  selector: 'app-log-outcome-badge',
  template: `<span
    class="badge"
    [class.badge--ok]="outcome() === 'ADDED'"
    [class.badge--muted]="outcome() === 'UPDATED'"
    [class.badge--danger]="outcome() === 'ITEM_FAILED' || outcome() === 'SOURCE_FAILED'"
    >{{ label() }}</span
  >`,
})
export class LogOutcomeBadge {
  readonly outcome = input.required<IngestionLogOutcome>();

  protected readonly label = computed(() => LOG_OUTCOME_LABELS[this.outcome()]);
}
