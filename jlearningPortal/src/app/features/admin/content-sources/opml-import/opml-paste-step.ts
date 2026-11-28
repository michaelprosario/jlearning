import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { OpmlImportStore } from './opml-import.store';

/** ADM-04 step 1: paste OPML text. */
@Component({
  selector: 'app-opml-paste-step',
  imports: [RouterLink],
  template: `
    <section aria-labelledby="opml-step-heading">
      <h2 id="opml-step-heading" tabindex="-1">Paste your OPML</h2>
      <p>
        Export your subscriptions as OPML from a podcast app or feed reader, open the file in a text
        editor, and paste everything here. Nothing is saved until you confirm on the next steps.
      </p>
      @if (store.previewError(); as message) {
        <p class="alert alert--error" role="alert" id="opml-text-error">{{ message }}</p>
      }
      <form novalidate (submit)="onSubmit($event)">
        <div class="field">
          <label for="opml-text">OPML</label>
          <textarea
            id="opml-text"
            class="opml-text"
            rows="14"
            spellcheck="false"
            autocomplete="off"
            placeholder='<opml version="2.0"> …'
            [value]="store.opmlText()"
            (input)="onInput($event)"
            [attr.aria-invalid]="store.previewError() ? true : null"
            [attr.aria-describedby]="
              store.previewError() ? 'opml-text-hint opml-text-error' : 'opml-text-hint'
            "
          ></textarea>
          <p class="field-hint" id="opml-text-hint">Up to 1 MB and 100 feeds per import.</p>
        </div>
        <div class="form-actions">
          <button class="button button--primary" type="submit" [disabled]="store.previewing()">
            {{ store.previewing() ? 'Reading OPML…' : 'Review entries' }}
          </button>
          <a class="button" routerLink="/admin/content-sources">Cancel</a>
        </div>
      </form>
    </section>
  `,
})
export class OpmlPasteStep {
  protected readonly store = inject(OpmlImportStore);

  protected onInput(event: Event): void {
    this.store.opmlText.set((event.target as HTMLTextAreaElement).value);
  }

  protected async onSubmit(event: Event): Promise<void> {
    event.preventDefault();
    const ok = await this.store.preview();
    if (!ok) {
      document.getElementById('opml-text')?.focus();
    }
  }
}
