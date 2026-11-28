import { TestBed } from '@angular/core/testing';
import { ApiResult } from '../../../../core/api/api.models';
import { ContentSourceInput } from '../content-source.models';
import { ContentSourcesApi } from '../content-sources.api';
import { OpmlImportPreview, OpmlImportRow } from './opml-import.models';
import { OpmlImportStore } from './opml-import.store';

const ok = <T>(data: T, messages: string[] = []): ApiResult<T> => ({
  success: true,
  data,
  errorType: null,
  messages,
  validationErrors: [],
});

const invalid = <T>(field: string, message: string): ApiResult<T> => ({
  success: false,
  data: null,
  errorType: 'VALIDATION',
  // Mirrors the API: a generic message plus the field errors.
  messages: ['One or more fields are invalid.'],
  validationErrors: [{ field, message }],
});

function row(index: number, overrides: Partial<OpmlImportRow> = {}): OpmlImportRow {
  return {
    index,
    name: `Feed ${index}`,
    description: null,
    feedUrl: `https://example.com/${index}.xml`,
    detectedType: null,
    status: 'READY',
    message: null,
    ...overrides,
  };
}

function preview(rows: OpmlImportRow[]): OpmlImportPreview {
  return {
    documentTitle: 'My feeds',
    rows,
    counts: {
      total: rows.length,
      ready: 0,
      nameTaken: 0,
      alreadyRegistered: 0,
      duplicateInFile: 0,
      invalid: 0,
    },
  };
}

class FakeApi {
  previewResult: ApiResult<OpmlImportPreview> = ok(preview([]));
  added: { input: ContentSourceInput; startIngestion?: boolean }[] = [];
  failFor = new Map<string, ApiResult<never>>();
  inFlight = 0;
  peak = 0;

  previewOpml = vi.fn(async () => this.previewResult);

  add = vi.fn(async (input: ContentSourceInput, options: { startIngestion?: boolean } = {}) => {
    this.inFlight++;
    this.peak = Math.max(this.peak, this.inFlight);
    await new Promise((resolve) => setTimeout(resolve));
    this.inFlight--;
    this.added.push({ input, startIngestion: options.startIngestion });
    return this.failFor.get(input.feedLocator) ?? ok({ id: 'new', name: input.name });
  });
}

describe('OpmlImportStore', () => {
  let api: FakeApi;
  let store: OpmlImportStore;

  beforeEach(() => {
    api = new FakeApi();
    TestBed.configureTestingModule({
      providers: [OpmlImportStore, { provide: ContentSourcesApi, useValue: api }],
    });
    store = TestBed.inject(OpmlImportStore);
  });

  async function load(rows: OpmlImportRow[]): Promise<void> {
    api.previewResult = ok(preview(rows), ['Found feeds.']);
    store.opmlText.set('<opml/>');
    await store.preview();
  }

  it('requires text before asking the server', async () => {
    expect(await store.preview()).toBe(false);
    expect(store.previewError()).toBe('Paste the contents of an OPML file.');
    expect(api.previewOpml).not.toHaveBeenCalled();
  });

  it('shows the server error and stays on the paste step', async () => {
    api.previewResult = invalid('opml', "This isn't valid OPML: no <body> element was found.");
    store.opmlText.set('<opml/>');

    expect(await store.preview()).toBe(false);
    expect(store.step()).toBe('paste');
    expect(store.previewError()).toContain('no <body>');
  });

  it('includes ready and name-taken rows by default and skips the rest', async () => {
    await load([
      row(0),
      row(1, { status: 'NAME_TAKEN', message: 'Taken.' }),
      row(2, { status: 'ALREADY_REGISTERED' }),
      row(3, { status: 'DUPLICATE_IN_FILE' }),
      row(4, { status: 'INVALID', feedUrl: null }),
    ]);

    expect(store.step()).toBe('review');
    expect(store.rows().map((r) => r.included)).toEqual([true, true, false, false, false]);
    expect(store.previewMessage()).toBe('Found feeds.');
  });

  it('blocks the import until a taken name is changed', async () => {
    await load([row(0), row(1, { name: 'Taken', status: 'NAME_TAKEN', message: 'Taken.' })]);

    expect(store.nameProblems().get(1)).toBe('Taken.');
    expect(store.canImport()).toBe(false);

    store.rename(1, 'Fresh name');
    expect(store.canImport()).toBe(true);
  });

  it('checks blank, too long and repeated names among included rows', async () => {
    await load([row(0), row(1), row(2)]);

    store.rename(0, '  ');
    store.rename(1, 'x'.repeat(121));
    store.rename(2, 'FEED 0');
    store.rename(0, 'feed 0');

    expect(store.nameProblems().get(1)).toContain('at most 120');
    expect(store.nameProblems().get(2)).toContain('same name');

    store.toggle(2);
    expect(store.nameProblems().has(2)).toBe(false);
  });

  it('lets the admin remove and restore rows, but never an invalid one', async () => {
    await load([row(0), row(1, { status: 'INVALID' })]);

    store.toggle(0);
    store.toggle(1);
    expect(store.rows().map((r) => r.included)).toEqual([false, false]);
    expect(store.canImport()).toBe(false);

    store.toggle(0);
    expect(store.toImport().map((r) => r.index)).toEqual([0]);
  });

  it('imports included rows three at a time without starting ingestion per source', async () => {
    await load([row(0), row(1), row(2), row(3), row(4, { status: 'ALREADY_REGISTERED' })]);
    store.ingestionEnabled.set(false);
    store.rename(0, '  Renamed  ');

    await store.startImport();

    expect(store.step()).toBe('import');
    expect(api.peak).toBe(3);
    expect(api.added).toHaveLength(4);
    expect(api.added.every((a) => a.startIngestion === false)).toBe(true);
    const first = api.added.find((a) => a.input.feedLocator.endsWith('/0.xml'))!.input;
    expect(first).toMatchObject({
      name: 'Renamed',
      autoDetectType: true,
      sourceType: '',
      ingestionEnabled: false,
    });
    expect(store.progress()).toMatchObject({ total: 4, imported: 4, failed: 0, done: 4 });
    expect(store.importing()).toBe(false);
  });

  it('records failures per row and retries only the failed ones', async () => {
    await load([row(0), row(1)]);
    api.failFor.set(
      'https://example.com/1.xml',
      invalid('feedLocator', "Couldn't fetch the feed: HTTP 404"),
    );

    await store.startImport();

    expect(store.rows()[1]).toMatchObject({
      importState: 'failed',
      error: "Couldn't fetch the feed: HTTP 404",
    });
    expect(store.progress()).toMatchObject({ imported: 1, failed: 1 });

    api.failFor.clear();
    api.added = [];
    await store.retryFailed();

    expect(api.added.map((a) => a.input.feedLocator)).toEqual(['https://example.com/1.xml']);
    expect(store.progress()).toMatchObject({ imported: 2, failed: 0 });
  });

  it('stops starting rows when asked and can resume the rest', async () => {
    await load([row(0), row(1), row(2), row(3), row(4)]);

    const running = store.startImport();
    store.stop();
    await running;

    const waiting = store.rows().filter((r) => r.importState === 'waiting').length;
    expect(waiting).toBe(2);
    expect(store.progress().imported).toBe(3);

    await store.resume();
    expect(store.progress()).toMatchObject({ imported: 5, waiting: 0 });
  });

  it('after going back, imported rows are locked and only the rest are imported again', async () => {
    await load([row(0), row(1)]);
    api.failFor.set(
      'https://example.com/1.xml',
      invalid('name', 'A content source with this name already exists.'),
    );
    await store.startImport();

    store.back();
    expect(store.step()).toBe('review');
    store.toggle(0);
    expect(store.rows()[0].included).toBe(true);
    expect(store.toImport().map((r) => r.index)).toEqual([1]);

    api.failFor.clear();
    store.rename(1, 'Another name');
    api.added = [];
    await store.startImport();
    expect(api.added.map((a) => a.input.name)).toEqual(['Another name']);
  });
});
