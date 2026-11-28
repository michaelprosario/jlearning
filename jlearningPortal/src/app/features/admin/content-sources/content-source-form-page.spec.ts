import { Component } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ContentSourceFormPage } from './content-source-form-page';

@Component({ template: '' })
class Blank {}

const ok = <T>(data: T) => ({
  success: true,
  data,
  errorType: null,
  messages: [],
  validationErrors: [],
});

describe('ContentSourceFormPage', () => {
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [ContentSourceFormPage],
      providers: [
        provideRouter([{ path: '**', component: Blank }]),
        provideHttpClient(),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
  });

  /** Lets awaited HTTP continuations run, then waits for rendering. */
  async function settle(fixture: { whenStable(): Promise<unknown> }): Promise<void> {
    for (let i = 0; i < 3; i++) {
      await new Promise((resolve) => setTimeout(resolve));
      await fixture.whenStable();
    }
  }

  function type(el: HTMLElement, selector: string, value: string): void {
    const input = el.querySelector<HTMLInputElement>(selector)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  function button(el: HTMLElement, text: string): HTMLButtonElement {
    return [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(text))!;
  }

  it('validates with auto-detect, shows a preview and pre-fills the name', async () => {
    const fixture = TestBed.createComponent(ContentSourceFormPage);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    type(el, '#src-locator', 'https://example.com/rss.xml');

    button(el, 'Validate feed').click();
    await fixture.whenStable();
    const req = http.expectOne('/api/v1/admin/content-sources/validate-feed');
    expect(req.request.body).toEqual({
      sourceType: null,
      feedLocator: 'https://example.com/rss.xml',
      autoDetectType: true,
    });
    req.flush(
      ok({
        sourceType: 'RSS',
        typeDetected: true,
        feedLocator: {
          value: 'https://example.com/rss.xml',
          resolvedFeedUrl: 'https://example.com/rss.xml',
        },
        feedTitle: 'SE Radio',
        feedDescription: 'For developers',
        recentEntries: [{ title: 'Episode 600', publishedAt: '2026-11-20T10:00:00Z', link: null }],
      }),
    );
    await settle(fixture);

    expect(el.textContent).toContain('Feed is valid: SE Radio');
    expect(el.textContent).toContain('Episode 600');
    expect(el.querySelector<HTMLInputElement>('#src-name')!.value).toBe('SE Radio');
  });

  it('shows server field errors next to the field after saving', async () => {
    const fixture = TestBed.createComponent(ContentSourceFormPage);
    await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    type(el, '#src-name', 'SE Radio');
    type(el, '#src-locator', 'https://example.com/rss.xml');

    el.querySelector('form')!.dispatchEvent(new Event('submit'));
    await fixture.whenStable();
    const req = http.expectOne('/api/v1/admin/content-sources/add');
    expect(req.request.body.autoDetectType).toBe(true);
    expect(req.request.body.ingestionEnabled).toBe(true);
    req.flush(
      {
        success: false,
        data: null,
        errorType: 'VALIDATION',
        messages: ['One or more fields are invalid.'],
        validationErrors: [
          { field: 'feedLocator', message: 'This feed is already registered as a content source.' },
        ],
      },
      { status: 400, statusText: 'Bad Request' },
    );
    await settle(fixture);

    expect(el.querySelector('#src-locator-error')?.textContent).toContain('already registered');
    expect(el.querySelector('#src-locator')?.getAttribute('aria-invalid')).toBe('true');
  });
});
