import { Component } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { IngestionRunPage } from './ingestion-run-page';
import { IngestionRunsPage, POLL_INTERVAL_MS } from './ingestion-runs-page';
import { IngestionLogPage } from './ingestion-log-page';
import { IngestionLogEntry, IngestionRun, IngestionRunSummary } from './ingestion.models';

@Component({ template: '' })
class Blank {}

const ok = <T>(data: T, messages: string[] = []) => ({
  success: true,
  data,
  errorType: null,
  messages,
  validationErrors: [],
});

const totals = {
  sourcesProcessed: 2,
  sourcesFailed: 1,
  added: 3,
  updated: 1,
  skipped: 4,
  failed: 0,
};

function summary(overrides: Partial<IngestionRunSummary> = {}): IngestionRunSummary {
  return {
    id: 'run-1',
    trigger: 'SCHEDULED',
    triggeredBy: null,
    scopeSourceId: null,
    scopeSourceName: null,
    status: 'PARTIALLY_FAILED',
    startedAt: '2026-11-27T02:00:00Z',
    finishedAt: '2026-11-27T02:04:31Z',
    totals,
    failureReason: null,
    ...overrides,
  };
}

const page = (items: IngestionRunSummary[]) => ({
  items,
  page: 0,
  pageSize: 20,
  totalItems: items.length,
});

/** Lets awaited HTTP continuations run, then waits for rendering. */
async function settle(fixture: { whenStable(): Promise<unknown> }): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
  }
}

function button(el: HTMLElement, text: string): HTMLButtonElement {
  return [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(text))!;
}

describe('Ingestion pages', () => {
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

  it('lists the run history with status and totals', async () => {
    const fixture = TestBed.createComponent(IngestionRunsPage);
    http.expectOne('/api/v1/admin/ingestion/runs').flush(ok(page([summary()])));
    await settle(fixture);
    const el = fixture.nativeElement as HTMLElement;

    const row = el.querySelector('tbody tr')!;
    expect(row.textContent).toContain('Scheduled');
    expect(row.textContent).toContain('All active sources');
    expect(row.textContent).toContain('Partially failed');
    expect(row.textContent).toContain('1 failed');
    expect(row.querySelector('a')?.getAttribute('href')).toBe('/admin/ingestion/runs/run-1');
  });

  it('starts a run and shows the server message', async () => {
    const fixture = TestBed.createComponent(IngestionRunsPage);
    http.expectOne('/api/v1/admin/ingestion/runs').flush(ok(page([])));
    await settle(fixture);
    const el = fixture.nativeElement as HTMLElement;
    expect(el.textContent).toContain('No ingestion runs yet');

    button(el, 'Run now').click();
    const trigger = http.expectOne('/api/v1/admin/ingestion/trigger');
    expect(trigger.request.body).toEqual({ sourceId: null });
    trigger.flush(
      ok(summary({ status: 'RUNNING' }), ['Ingestion started for all active sources.']),
    );
    await settle(fixture);
    http
      .expectOne('/api/v1/admin/ingestion/runs')
      .flush(ok(page([summary({ status: 'SUCCEEDED', finishedAt: '2026-11-27T02:01:00Z' })])));
    await settle(fixture);

    expect(el.querySelector('[role="status"]')?.textContent).toContain(
      'Ingestion started for all active sources.',
    );
  });

  it('explains when a run is already in progress', async () => {
    const fixture = TestBed.createComponent(IngestionRunsPage);
    http.expectOne('/api/v1/admin/ingestion/runs').flush(ok(page([])));
    await settle(fixture);
    const el = fixture.nativeElement as HTMLElement;

    button(el, 'Run now').click();
    http.expectOne('/api/v1/admin/ingestion/trigger').flush(
      {
        success: false,
        data: null,
        errorType: 'CONFLICT',
        messages: ['Ingestion already running.'],
        validationErrors: [],
      },
      { status: 409, statusText: 'Conflict' },
    );
    await settle(fixture);

    expect(el.querySelector('[role="alert"]')?.textContent).toContain('Ingestion already running.');
  });

  it('disables Run now and refreshes while a run is in progress', async () => {
    vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout'] });
    try {
      const fixture = TestBed.createComponent(IngestionRunsPage);
      const running = ok(page([summary({ status: 'RUNNING', finishedAt: null })]));
      http.expectOne('/api/v1/admin/ingestion/runs').flush(running);
      for (let i = 0; i < 5; i++) {
        await Promise.resolve();
      }
      await fixture.whenStable();
      const el = fixture.nativeElement as HTMLElement;

      expect(button(el, 'Run now').disabled).toBe(true);
      expect(el.textContent).toContain('this list refreshes on its own');

      await vi.advanceTimersByTimeAsync(POLL_INTERVAL_MS);
      http.expectOne('/api/v1/admin/ingestion/runs').flush(ok(page([summary()])));
      fixture.destroy();
    } finally {
      vi.useRealTimers();
    }
  });

  it('shows per-source results and errors for one run', async () => {
    const run: IngestionRun = {
      ...summary(),
      itemLogAvailable: false,
      sourceResults: [
        {
          sourceId: 's1',
          sourceName: 'SE Radio',
          status: 'SUCCEEDED',
          added: 3,
          updated: 1,
          skipped: 4,
          failed: 0,
          errors: [],
          durationMs: 2140,
        },
        {
          sourceId: 's2',
          sourceName: 'Broken Feed',
          status: 'FAILED',
          added: 0,
          updated: 0,
          skipped: 0,
          failed: 0,
          errors: ['HTTP 404 fetching feed'],
          durationMs: 950,
        },
      ],
    };
    const fixture = TestBed.createComponent(IngestionRunPage);
    fixture.componentRef.setInput('id', 'run-1');
    await fixture.whenStable();
    const req = http.expectOne('/api/v1/admin/ingestion/run-details');
    expect(req.request.body).toEqual({ runId: 'run-1' });
    req.flush(ok(run));
    await settle(fixture);
    const el = fixture.nativeElement as HTMLElement;

    const rows = el.querySelectorAll('tbody tr');
    expect(rows.length).toBe(2);
    expect(rows[0].textContent).toContain('2.1');
    expect(rows[1].textContent).toContain('Broken Feed');
    expect(rows[1].textContent).toContain('HTTP 404 fetching feed');
    expect(rows[1].textContent).toContain('Failed');
    expect(el.textContent).toContain('No item log is available for this run');
  });

  // ADM-05 ingestion log

  function logEntry(overrides: Partial<IngestionLogEntry> = {}): IngestionLogEntry {
    return {
      id: 'e1',
      runId: 'run-1',
      trigger: 'MANUAL',
      runScope: 'SINGLE_SOURCE',
      sourceId: 's1',
      sourceName: 'SE Radio',
      contentItemId: 'item-1',
      externalId: 'ep-612',
      itemTitle: 'Episode 612',
      outcome: 'ADDED',
      failureStage: null,
      reason: null,
      occurredAt: '2026-12-03T02:00:14Z',
      ...overrides,
    };
  }

  const logPage = (items: IngestionLogEntry[]) => ({
    items,
    page: 0,
    pageSize: 20,
    totalItems: items.length,
  });

  function flushSources(): void {
    http
      .expectOne('/api/v1/admin/content-sources/search')
      .flush(
        ok({ items: [{ id: 's1', name: 'SE Radio' }], page: 0, pageSize: 100, totalItems: 1 }),
      );
  }

  it('lists the ingestion log with outcome, reason and run', async () => {
    const fixture = TestBed.createComponent(IngestionLogPage);
    await fixture.whenStable();
    flushSources();
    const req = http.expectOne('/api/v1/admin/ingestion/log');
    expect(req.request.body).toEqual({
      runId: null,
      sourceId: null,
      outcomes: null,
      trigger: null,
      runScope: null,
      from: null,
      to: null,
      page: 0,
      pageSize: 20,
    });
    req.flush(
      ok(
        logPage([
          logEntry(),
          logEntry({
            id: 'e2',
            contentItemId: null,
            externalId: 'guid-9',
            itemTitle: 'Bad episode',
            outcome: 'ITEM_FAILED',
            failureStage: 'PARSE',
            reason: 'Entry "Bad episode" was skipped because it has no enclosure URL.',
          }),
          logEntry({
            id: 'e3',
            contentItemId: null,
            externalId: null,
            itemTitle: null,
            outcome: 'SOURCE_FAILED',
            failureStage: 'FETCH',
            reason: 'HTTP 500 fetching feed',
            trigger: 'MANUAL',
            runScope: 'ALL_SOURCES',
          }),
        ]),
      ),
    );
    await settle(fixture);
    const el = fixture.nativeElement as HTMLElement;

    const rows = el.querySelectorAll('tbody tr');
    expect(rows.length).toBe(3);
    expect(rows[0].textContent).toContain('Added');
    expect(rows[0].textContent).toContain('Manual (one source)');
    expect(rows[0].querySelector('th a')?.getAttribute('href')).toBe('/podcasts/item-1');
    expect(rows[1].textContent).toContain('Item failed');
    expect(rows[1].textContent).toContain('Entry could not be read');
    expect(rows[1].textContent).toContain('no enclosure URL');
    expect(rows[1].querySelector('th a')).toBeNull();
    expect(rows[2].textContent).toContain('Whole feed');
    expect(rows[2].textContent).toContain('Feed could not be read');
    expect(rows[2].textContent).toContain('Manual (all)');
    expect(el.querySelector('option[value="s1"]')?.textContent).toContain('SE Radio');
  });

  it('applies filters from the address, including whole days for the date range', async () => {
    const fixture = TestBed.createComponent(IngestionLogPage);
    fixture.componentRef.setInput('outcome', 'FAILURES');
    fixture.componentRef.setInput('sourceId', 's1');
    fixture.componentRef.setInput('scope', 'ALL_SOURCES');
    fixture.componentRef.setInput('trigger', 'not-a-trigger');
    fixture.componentRef.setInput('from', '2026-11-01');
    fixture.componentRef.setInput('to', '2026-11-30');
    await fixture.whenStable();
    flushSources();
    const req = http.expectOne('/api/v1/admin/ingestion/log');

    expect(req.request.body).toEqual(
      expect.objectContaining({
        sourceId: 's1',
        outcomes: ['ITEM_FAILED', 'SOURCE_FAILED'],
        trigger: null,
        runScope: 'ALL_SOURCES',
        from: '2026-11-01T00:00:00.000Z',
        to: '2026-12-01T00:00:00.000Z',
      }),
    );
    req.flush(ok(logPage([])));
    await settle(fixture);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('No log entries');
  });

  it('shows the run item log with a failures-only toggle', async () => {
    const run: IngestionRun = { ...summary(), itemLogAvailable: true, sourceResults: [] };
    const fixture = TestBed.createComponent(IngestionRunPage);
    fixture.componentRef.setInput('id', 'run-1');
    await fixture.whenStable();
    http.expectOne('/api/v1/admin/ingestion/run-details').flush(ok(run));
    await settle(fixture);
    const first = http.expectOne('/api/v1/admin/ingestion/log');
    expect(first.request.body).toEqual(expect.objectContaining({ runId: 'run-1', outcomes: null }));
    first.flush(ok(logPage([logEntry()])));
    await settle(fixture);
    const el = fixture.nativeElement as HTMLElement;

    const items = el.querySelector('[aria-label="Items in this run"]')!;
    expect(items.textContent).toContain('Episode 612');
    expect(items.querySelector('thead')?.textContent).not.toContain('Run');

    const toggle = el.querySelector<HTMLInputElement>('#items-failures-only')!;
    toggle.checked = true;
    toggle.dispatchEvent(new Event('change'));
    const filtered = http.expectOne('/api/v1/admin/ingestion/log');
    expect(filtered.request.body).toEqual(
      expect.objectContaining({
        runId: 'run-1',
        outcomes: ['ITEM_FAILED', 'SOURCE_FAILED'],
        page: 0,
      }),
    );
    filtered.flush(ok(logPage([])));
    await settle(fixture);
    expect(el.textContent).toContain('No items failed in this run.');
  });
});
