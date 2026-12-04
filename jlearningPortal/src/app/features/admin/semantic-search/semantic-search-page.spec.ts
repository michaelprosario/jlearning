import { Component } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { SemanticSearchPage, STATUS_POLL_MS } from './semantic-search-page';
import { EmbeddingStatus, SemanticSearchResult } from './semantic-search.models';

@Component({ template: '' })
class Blank {}

const ok = <T>(data: T, messages: string[] = []) => ({
  success: true,
  data,
  errorType: null,
  messages,
  validationErrors: [],
});

const failure = (errorType: string, message: string) => ({
  success: false,
  data: null,
  errorType,
  messages: [message],
  validationErrors: [],
});

function status(overrides: Partial<EmbeddingStatus> = {}): EmbeddingStatus {
  return {
    enabled: true,
    model: 'BAAI/bge-small-en-v1.5@5c38ec7',
    dimensions: 384,
    totalItems: 200,
    embeddedItems: 150,
    pendingItems: 50,
    indexStatus: 'READY',
    populateRunning: false,
    lastPass: null,
    lastPassFinishedAt: null,
    ...overrides,
  };
}

const sources = { items: [{ id: 's1', name: 'SE Radio' }], page: 0, pageSize: 100, totalItems: 1 };

const results: SemanticSearchResult = {
  query: 'dependency injection',
  model: 'BAAI/bge-small-en-v1.5@5c38ec7',
  tookMs: 27,
  results: [
    {
      contentItemId: 'i1',
      title: 'Inversion of control',
      sourceId: 's1',
      sourceName: 'SE Radio',
      contentDate: '2026-11-20T10:00:00Z',
      mediaType: 'AUDIO',
      visibility: 'VISIBLE',
      score: 0.8654,
      descriptionSnippet: 'How containers wire beans',
    },
    {
      contentItemId: 'i2',
      title: 'Hidden episode',
      sourceId: 's1',
      sourceName: 'SE Radio',
      contentDate: '2026-11-19T10:00:00Z',
      mediaType: 'AUDIO',
      visibility: 'HIDDEN',
      score: 0.81,
      descriptionSnippet: null,
    },
  ],
};

async function settle(fixture: { whenStable(): Promise<unknown> }): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
  }
}

function button(el: HTMLElement, text: string): HTMLButtonElement {
  return [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(text))!;
}

function type(input: HTMLInputElement, value: string): void {
  input.value = value;
  input.dispatchEvent(new Event('input'));
}

describe('SemanticSearchPage', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: '**', component: Blank }]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  async function open(s: EmbeddingStatus = status()) {
    const fixture = TestBed.createComponent(SemanticSearchPage);
    http.expectOne('/api/v1/admin/embeddings/status').flush(ok(s));
    http.expectOne('/api/v1/admin/content-sources/search').flush(ok(sources));
    await settle(fixture);
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  it('shows the model, coverage, waiting items and index status', async () => {
    const { el } = await open();

    const summary = el.querySelector('.run-summary')!.textContent!;
    expect(summary).toContain('BAAI/bge-small-en-v1.5@5c38ec7');
    expect(summary).toContain('150 of 200 items (75%)');
    expect(summary).toContain('50 items');
    expect(summary).toContain('Index ready');
  });

  it('explains when embeddings are turned off and disables search', async () => {
    const { el } = await open(status({ enabled: false, model: null, indexStatus: 'MISSING' }));

    expect(el.textContent).toContain('Embeddings are turned off');
    expect(button(el, 'Populate')).toBeUndefined();
    expect(button(el, 'Search').disabled).toBe(true);
  });

  it('populates in the background and refreshes the counts until done', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    try {
      const { fixture, el } = await open();
      const select = el.querySelector<HTMLSelectElement>('#populate-scope')!;
      select.value = 'ALL';
      select.dispatchEvent(new Event('change'));

      button(el, 'Populate embeddings').click();
      const populate = http.expectOne('/api/v1/admin/embeddings/populate');
      expect(populate.request.body).toEqual({ scope: 'ALL' });
      populate.flush(
        ok({ scope: 'ALL', model: 'm', pendingItems: 50 }, ['Checking every content item.']),
      );
      await settle(fixture);
      http
        .expectOne('/api/v1/admin/embeddings/status')
        .flush(ok(status({ populateRunning: true })));
      await settle(fixture);

      expect(el.querySelector('[role="status"].alert')?.textContent).toContain(
        'Checking every content item.',
      );
      expect(button(el, 'Embedding…').disabled).toBe(true);

      vi.advanceTimersByTime(STATUS_POLL_MS);
      http.expectOne('/api/v1/admin/embeddings/status').flush(
        ok(
          status({
            embeddedItems: 200,
            pendingItems: 0,
            lastPass: {
              model: 'm',
              checked: 200,
              embedded: 50,
              alreadyEmbedded: 150,
              failed: 0,
              durationMs: 9000,
              skippedReason: null,
            },
          }),
        ),
      );
      await settle(fixture);

      expect(el.textContent).toContain('50 embedded, 150 already current');
      expect(button(el, 'Populate embeddings').disabled).toBe(false);
    } finally {
      vi.useRealTimers();
    }
  });

  it('shows "already running" from the server', async () => {
    const { fixture, el } = await open();

    button(el, 'Populate embeddings').click();
    http
      .expectOne('/api/v1/admin/embeddings/populate')
      .flush(failure('CONFLICT', 'Embedding already running.'), {
        status: 409,
        statusText: 'Conflict',
      });
    await settle(fixture);

    expect(el.querySelector('[role="alert"]')?.textContent).toContain('Embedding already running.');
  });

  it('searches and lists matches with scores, best first', async () => {
    const { fixture, el } = await open();
    type(el.querySelector<HTMLInputElement>('#semantic-query')!, '  dependency injection ');
    const source = el.querySelector<HTMLSelectElement>('#semantic-source')!;
    source.value = 's1';
    source.dispatchEvent(new Event('input'));
    await settle(fixture);

    button(el, 'Search').click();
    const search = http.expectOne('/api/v1/admin/semantic-search/query');
    expect(search.request.body).toEqual({
      query: 'dependency injection',
      limit: 10,
      sourceId: 's1',
      includeHidden: false,
    });
    search.flush(ok(results));
    await settle(fixture);

    const rows = el.querySelectorAll('tbody tr');
    expect(rows.length).toBe(2);
    expect(rows[0].textContent).toContain('0.865');
    expect(rows[0].textContent).toContain('Inversion of control');
    expect(rows[0].textContent).toContain('How containers wire beans');
    expect(rows[0].querySelector('a')?.getAttribute('href')).toBe('/podcasts/i1');
    expect(rows[1].textContent).toContain('Hidden');
    expect(el.textContent).toContain('2 matches for “dependency injection” in 27 ms');
  });

  it('asks for a query before searching', async () => {
    const { fixture, el } = await open();

    button(el, 'Search').click();
    await settle(fixture);

    expect(el.querySelector('#semantic-query-error')?.textContent).toContain(
      'Enter something to search for.',
    );
    http.expectNone('/api/v1/admin/semantic-search/query');
  });

  it('shows why search is unavailable', async () => {
    const { fixture, el } = await open();
    type(el.querySelector<HTMLInputElement>('#semantic-query')!, 'rust');
    await settle(fixture);

    button(el, 'Search').click();
    http
      .expectOne('/api/v1/admin/semantic-search/query')
      .flush(failure('UNAVAILABLE', 'The vector search index is still being built.'), {
        status: 503,
        statusText: 'Service Unavailable',
      });
    await settle(fixture);

    expect(el.querySelector('[role="alert"]')?.textContent).toContain('still being built');
  });
});
