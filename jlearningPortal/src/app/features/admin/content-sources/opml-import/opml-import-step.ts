import { Component, computed, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { OpmlImportStore } from './opml-import.store';
import { IMPORT_STATE_LABELS, WizardRow } from './opml-import.models';

/** ADM-04 step 3: add the chosen sources, with live progress, Stop and Retry. */
@Component({
  selector: 'app-opml-import-step',
  imports: [RouterLink],
  template: `
    <section aria-labelledby="opml-step-heading">
      <h2 id="opml-step-heading" tabindex="-1">
        {{ finished() ? 'Import finished' : 'Importing sources' }}
      </h2>

      <div class="opml-progress">
        <label for="opml-progress">Progress</label>
        <progress id="opml-progress" [max]="progress().total" [value]="progress().done"></progress>
        <p class="opml-progress__text" role="status">{{ statusText() }}</p>
      </div>

      @if (finished() && progress().imported > 0) {
        <p class="alert alert--info">
          New sources are imported in the next daily ingestion run, or you can start a run now from
          the <a routerLink="/admin/ingestion">Ingestion</a> page.
        </p>
      }

      <ul class="opml-rows" aria-label="Import results">
        @for (row of batchRows(); track row.index) {
          <li class="opml-row">
            <div class="opml-row__main">
              <span class="opml-row__name">{{ row.editedName }}</span>
              <span class="cell-sub opml-row__url">{{ row.feedUrl }}</span>
              @if (row.error) {
                <span class="field-error">{{ row.error }}</span>
              }
            </div>
            <div class="opml-row__side">
              <span class="badge" [class]="stateClass(row)">{{
                stateLabels[row.importState]
              }}</span>
            </div>
          </li>
        }
      </ul>

      <div class="form-actions">
        @if (store.importing()) {
          <button class="button" type="button" (click)="store.stop()">Stop</button>
        } @else {
          @if (progress().waiting > 0) {
            <button class="button button--primary" type="button" (click)="store.resume()">
              Import remaining
            </button>
          }
          @if (progress().failed > 0) {
            <button class="button button--primary" type="button" (click)="store.retryFailed()">
              Retry failed
            </button>
            <button class="button" type="button" (click)="store.back()">Back to review</button>
          }
          <a class="button" routerLink="/admin/content-sources">View content sources</a>
        }
      </div>
    </section>
  `,
})
export class OpmlImportStep {
  protected readonly store = inject(OpmlImportStore);
  protected readonly stateLabels = IMPORT_STATE_LABELS;
  protected readonly progress = this.store.progress;

  protected readonly batchRows = computed(() =>
    this.store.rows().filter((row) => row.importState !== 'none'),
  );
  protected readonly finished = computed(
    () => !this.store.importing() && this.progress().waiting === 0,
  );
  protected readonly statusText = computed(() => {
    const { total, done, imported, failed } = this.progress();
    if (!this.finished()) {
      return `${done} of ${total} done: ${imported} imported, ${failed} failed.`;
    }
    return `${imported} imported, ${failed} failed.`;
  });

  protected stateClass(row: WizardRow): string {
    switch (row.importState) {
      case 'imported':
        return 'badge--ok';
      case 'failed':
        return 'badge--danger';
      case 'importing':
        return 'badge--warn';
      default:
        return 'badge--muted';
    }
  }
}
