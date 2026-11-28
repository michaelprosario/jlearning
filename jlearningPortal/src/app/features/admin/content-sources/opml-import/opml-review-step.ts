import { Component, computed, inject } from '@angular/core';
import { OpmlImportStore } from './opml-import.store';
import {
  IMPORT_STATE_LABELS,
  MAX_NAME_LENGTH,
  STATUS_LABELS,
  WizardRow,
  isSelectable,
  typeLabel,
} from './opml-import.models';

/** ADM-04 step 2: review the feeds found, remove unwanted ones, fix names, and confirm. */
@Component({
  selector: 'app-opml-review-step',
  templateUrl: './opml-review-step.html',
})
export class OpmlReviewStep {
  protected readonly store = inject(OpmlImportStore);
  protected readonly statusLabels = STATUS_LABELS;
  protected readonly stateLabels = IMPORT_STATE_LABELS;
  protected readonly maxNameLength = MAX_NAME_LENGTH;
  protected readonly typeLabel = typeLabel;
  protected readonly isSelectable = isSelectable;

  protected readonly count = computed(() => this.store.toImport().length);
  protected readonly skipped = computed(
    () => this.store.rows().filter((row) => !row.included && row.importState !== 'imported').length,
  );

  protected statusClass(row: WizardRow): string {
    if (row.importState === 'imported') {
      return 'badge--ok';
    }
    switch (row.status) {
      case 'READY':
        return 'badge--ok';
      case 'NAME_TAKEN':
        return 'badge--warn';
      case 'INVALID':
        return 'badge--danger';
      default:
        return 'badge--muted';
    }
  }

  protected onRename(row: WizardRow, event: Event): void {
    this.store.rename(row.index, (event.target as HTMLInputElement).value);
  }

  protected onIngestionChange(event: Event): void {
    this.store.ingestionEnabled.set((event.target as HTMLInputElement).checked);
  }

  protected async onImport(): Promise<void> {
    await this.store.startImport();
  }
}
