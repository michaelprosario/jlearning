import { Injectable, computed, inject, signal } from '@angular/core';
import { ApiResult } from '../../../../core/api/api.models';
import { ContentSourcesApi } from '../content-sources.api';
import {
  MAX_NAME_LENGTH,
  WizardRow,
  WizardStep,
  isSelectable,
  nameKey,
} from './opml-import.models';
import { runWithConcurrency } from './run-with-concurrency';

/** How many sources are added at once. Each add fetches its feed once. */
export const IMPORT_CONCURRENCY = 3;

/**
 * ADM-04 wizard state. Provided by the wizard page, so it lives exactly as long as the page.
 * The server only classifies the OPML; this store holds the batch and drives the import by adding
 * the chosen rows one by one through the ADM-01 add command.
 */
@Injectable()
export class OpmlImportStore {
  private readonly api = inject(ContentSourcesApi);

  readonly step = signal<WizardStep>('paste');
  readonly opmlText = signal('');
  readonly documentTitle = signal<string | null>(null);
  readonly previewing = signal(false);
  readonly previewError = signal<string | null>(null);
  readonly previewMessage = signal<string | null>(null);
  readonly rows = signal<readonly WizardRow[]>([]);
  readonly ingestionEnabled = signal(true);
  readonly importing = signal(false);
  /** Indices of the rows queued by the latest Import, for progress. */
  private readonly batch = signal<readonly number[]>([]);
  private abort: AbortController | null = null;

  /** Rows that will be imported by the next Import: included and not imported yet. */
  readonly toImport = computed(() =>
    this.rows().filter((row) => row.included && row.importState !== 'imported'),
  );

  /** Name problems that block the import, by row index. */
  readonly nameProblems = computed(() => {
    const problems = new Map<number, string>();
    const seen = new Set<string>();
    for (const row of this.toImport()) {
      const name = row.editedName.trim();
      const key = nameKey(name);
      if (!name) {
        problems.set(row.index, 'Enter a name.');
      } else if (name.length > MAX_NAME_LENGTH) {
        problems.set(row.index, `Use at most ${MAX_NAME_LENGTH} characters.`);
      } else if (row.status === 'NAME_TAKEN' && key === nameKey(row.name)) {
        problems.set(row.index, row.message ?? 'This name is already used. Choose another.');
      } else if (seen.has(key)) {
        problems.set(row.index, 'Another feed in this import has the same name.');
      }
      seen.add(key);
    }
    return problems;
  });

  readonly canImport = computed(
    () => this.toImport().length > 0 && this.nameProblems().size === 0 && !this.importing(),
  );

  readonly progress = computed(() => {
    const queued = new Set(this.batch());
    const rows = this.rows().filter((row) => queued.has(row.index));
    const count = (state: WizardRow['importState']) =>
      rows.filter((row) => row.importState === state).length;
    const imported = count('imported');
    const failed = count('failed');
    return {
      total: rows.length,
      imported,
      failed,
      waiting: count('waiting'),
      done: imported + failed,
    };
  });

  readonly hasImported = computed(() => this.rows().some((row) => row.importState === 'imported'));

  /** Step 1 → 2: ask the server to parse and classify the OPML. */
  async preview(): Promise<boolean> {
    if (!this.opmlText().trim()) {
      this.previewError.set('Paste the contents of an OPML file.');
      return false;
    }
    this.previewing.set(true);
    this.previewError.set(null);
    const result = await this.api.previewOpml(this.opmlText());
    this.previewing.set(false);
    if (!result.success || !result.data) {
      this.previewError.set(messageOf(result, 'The OPML could not be read.'));
      return false;
    }
    this.documentTitle.set(result.data.documentTitle);
    this.previewMessage.set(result.messages[0] ?? null);
    this.rows.set(
      result.data.rows.map((row) => ({
        ...row,
        included: row.status === 'READY' || row.status === 'NAME_TAKEN',
        editedName: row.name,
        importState: 'none',
        error: null,
      })),
    );
    this.batch.set([]);
    this.step.set('review');
    return true;
  }

  toggle(index: number): void {
    this.updateRow(index, (row) =>
      isSelectable(row) && row.importState !== 'imported'
        ? { ...row, included: !row.included }
        : row,
    );
  }

  rename(index: number, name: string): void {
    this.updateRow(index, (row) => ({ ...row, editedName: name }));
  }

  /** Step 2 → 3: import every included row that isn't imported yet. */
  async startImport(): Promise<void> {
    if (!this.canImport()) {
      return;
    }
    const queued = this.toImport().map((row) => row.index);
    this.batch.set(queued);
    this.rows.update((rows) =>
      rows.map((row) =>
        queued.includes(row.index) ? { ...row, importState: 'waiting', error: null } : row,
      ),
    );
    this.step.set('import');
    await this.run();
  }

  /** Stops starting new rows. Rows already importing finish. */
  stop(): void {
    this.abort?.abort();
  }

  /** Continue with the rows that were waiting when the import stopped. */
  async resume(): Promise<void> {
    await this.run();
  }

  /** Queue the failed rows again. */
  async retryFailed(): Promise<void> {
    this.rows.update((rows) =>
      rows.map((row) =>
        row.importState === 'failed' ? { ...row, importState: 'waiting', error: null } : row,
      ),
    );
    await this.run();
  }

  back(): void {
    if (this.importing()) {
      return;
    }
    this.step.update((step) => (step === 'import' ? 'review' : 'paste'));
  }

  private async run(): Promise<void> {
    const queue = this.rows().filter((row) => row.importState === 'waiting');
    if (queue.length === 0 || this.importing()) {
      return;
    }
    this.abort = new AbortController();
    this.importing.set(true);
    await runWithConcurrency(
      queue.map((row) => row.index),
      IMPORT_CONCURRENCY,
      (index) => this.importRow(index),
      this.abort.signal,
    );
    this.importing.set(false);
    this.abort = null;
  }

  private async importRow(index: number): Promise<void> {
    const row = this.rows().find((r) => r.index === index);
    if (!row || row.importState !== 'waiting') {
      return;
    }
    this.updateRow(index, (r) => ({ ...r, importState: 'importing' }));
    const result = await this.api.add(
      {
        name: row.editedName.trim(),
        description: row.description ?? '',
        sourceType: '',
        feedLocator: row.feedUrl ?? '',
        ingestionEnabled: this.ingestionEnabled(),
        autoDetectType: true,
      },
      { startIngestion: false },
    );
    this.updateRow(index, (r) =>
      result.success
        ? { ...r, importState: 'imported', error: null }
        : { ...r, importState: 'failed', error: messageOf(result, "Couldn't import this feed.") },
    );
  }

  private updateRow(index: number, change: (row: WizardRow) => WizardRow): void {
    this.rows.update((rows) => rows.map((row) => (row.index === index ? change(row) : row)));
  }
}

/**
 * The specific reason for a failure. Validation failures carry a generic message ("One or more
 * fields are invalid.") plus field errors, so the first field error wins.
 */
function messageOf(result: ApiResult<unknown>, fallback: string): string {
  return result.validationErrors[0]?.message ?? result.messages[0] ?? fallback;
}
