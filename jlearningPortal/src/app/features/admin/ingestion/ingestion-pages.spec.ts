import { Component } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { IngestionRunPage } from './ingestion-run-page';
import { IngestionRunsPage, POLL_INTERVAL_MS } from './ingestion-runs-page';
import { IngestionRun, IngestionRunSummary } from './ingestion.models';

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
  });
});
