import { Component, Injector, afterNextRender, effect, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { OpmlImportStep } from './opml-import-step';
import { OpmlImportStore } from './opml-import.store';
import { WizardStep } from './opml-import.models';
import { OpmlPasteStep } from './opml-paste-step';
import { OpmlReviewStep } from './opml-review-step';

interface StepInfo {
  readonly id: WizardStep;
  readonly label: string;
}

/** ADM-04: import content sources from pasted OPML in three steps. */
@Component({
  selector: 'app-opml-import-page',
  imports: [RouterLink, OpmlPasteStep, OpmlReviewStep, OpmlImportStep],
  providers: [OpmlImportStore],
  host: { '(window:beforeunload)': 'onBeforeUnload($event)' },
  template: `
    <p class="breadcrumb"><a routerLink="/admin/content-sources">Content sources</a></p>
    <h1>Import from OPML</h1>

    <ol class="wizard-steps" aria-label="Steps">
      @for (step of steps; track step.id; let i = $index) {
        <li
          class="wizard-steps__item"
          [class.is-current]="store.step() === step.id"
          [class.is-done]="i < currentIndex()"
          [attr.aria-current]="store.step() === step.id ? 'step' : null"
        >
          <span class="wizard-steps__number" aria-hidden="true">{{ i + 1 }}</span>
          {{ step.label }}
        </li>
      }
    </ol>

    @switch (store.step()) {
      @case ('paste') {
        <app-opml-paste-step />
      }
      @case ('review') {
        <app-opml-review-step />
      }
      @case ('import') {
        <app-opml-import-step />
      }
    }
  `,
})
export class OpmlImportPage {
  protected readonly store = inject(OpmlImportStore);
  protected readonly steps: readonly StepInfo[] = [
    { id: 'paste', label: 'Paste' },
    { id: 'review', label: 'Review' },
    { id: 'import', label: 'Import' },
  ];

  constructor() {
    // After a step change, move focus to the new step's heading so screen readers announce it.
    const injector = inject(Injector);
    let first = true;
    effect(() => {
      this.store.step();
      if (first) {
        first = false;
        return;
      }
      afterNextRender(() => document.getElementById('opml-step-heading')?.focus(), { injector });
    });
  }

  protected currentIndex(): number {
    return this.steps.findIndex((step) => step.id === this.store.step());
  }

  /** Used by the route's `canDeactivate` guard. */
  canLeave(): boolean {
    return (
      !this.store.importing() ||
      confirm('Sources are still being imported. Leave anyway? Rows not started yet are skipped.')
    );
  }

  protected onBeforeUnload(event: BeforeUnloadEvent): void {
    if (this.store.importing()) {
      event.preventDefault();
    }
  }
}
