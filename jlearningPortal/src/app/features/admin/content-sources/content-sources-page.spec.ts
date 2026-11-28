import { Component } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ContentSource } from './content-source.models';
import { ContentSourcesPage } from './content-sources-page';

@Component({ template: '' })
class Blank {}

const ok = <T>(data: T, messages: string[] = []) => ({
  success: true,
  data,
  errorType: null,
  messages,
  validationErrors: [],
});

function source(overrides: Partial<ContentSource> = {}): ContentSource {
  return {
    id: 'src-1',
    name: 'SE Radio',
    description: null,
    sourceType: 'RSS',
    feedLocator: 'https://example.com/rss',
    resolvedFeedUrl: 'https://example.com/rss',
    status: 'ACTIVE',
    ingestionEnabled: true,
    unhealthy: false,
    lastIngestionAt: '2026-11-27T02:00:00Z',
    lastIngestionResult: 'NOT_MODIFIED',
    lastIngestionError: null,
    consecutiveFailures: 0,
    itemCount: 42,
    createdAt: '2026-11-01T00:00:00Z',
    updatedAt: '2026-11-27T02:00:00Z',
    ...overrides,
  };
}

async function settle(fixture: { whenStable(): Promise<unknown> }): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
  }
}

describe('ContentSourcesPage ingestion actions', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ContentSourcesPage],
      providers: [
        provideRouter([{ path: '**', component: Blank }]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  async function render(items: ContentSource[]) {
    const fixture = TestBed.createComponent(ContentSourcesPage);
    http
      .expectOne('/api/v1/admin/content-sources/search')
      .flush(ok({ items, page: 0, pageSize: 20, totalItems: items.length }));
    await settle(fixture);
    return { fixture, el: fixture.nativeElement as HTMLElement };
  }

  it('runs ingestion for one source', async () => {
    const { fixture, el } = await render([source()]);
    expect(el.textContent).toContain('Not modified');

    el.querySelector<HTMLButtonElement>('[aria-label="Run ingestion now for SE Radio"]')!.click();
    const req = http.expectOne('/api/v1/admin/ingestion/trigger');
    expect(req.request.body).toEqual({ sourceId: 'src-1' });
    req.flush(ok({ id: 'run-1', status: 'RUNNING' }, ['Ingestion started for SE Radio.']));
    await settle(fixture);

    expect(el.querySelector('[role="status"]')?.textContent).toContain(
      'Ingestion started for SE Radio.',
    );
  });

  it('offers Run now only for active sources with ingestion enabled', async () => {
    const { el } = await render([
      source({ id: 'a', name: 'Paused', ingestionEnabled: false }),
      source({ id: 'b', name: 'Gone', status: 'INACTIVE' }),
    ]);
    expect(el.querySelector('[aria-label^="Run ingestion now"]')).toBeNull();
  });

  it('shows why an unhealthy source is failing as text, not only a tooltip', async () => {
    const { el } = await render([
      source({
        unhealthy: true,
        consecutiveFailures: 3,
        lastIngestionResult: 'FAILED',
        lastIngestionError: 'HTTP 404 fetching feed',
      }),
    ]);
    const row = el.querySelector('tbody tr')!;
    expect(row.textContent).toContain('Unhealthy');
    expect(row.textContent).toContain('Failed 3 runs in a row');
    expect(row.textContent).toContain('HTTP 404 fetching feed');
  });
});
