import { Component } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { PodcastListItem } from '../podcasts/podcast.models';
import { LearnerSource } from './source.models';
import { SourcePage } from './source-page';
import { SourcesPage } from './sources-page';

@Component({ template: '' })
class Blank {}

const ok = <T>(data: T, messages: string[] = []) => ({
  success: true,
  data,
  errorType: null,
  messages,
  validationErrors: [],
});

const page = <T>(items: T[], extra: Partial<{ page: number; totalItems: number }> = {}) => ({
  items,
  page: 0,
  pageSize: 20,
  totalItems: items.length,
  ...extra,
});

function source(overrides: Partial<LearnerSource> = {}): LearnerSource {
  return {
    id: 's1',
    name: 'SE Radio',
    description: 'Interviews with software engineers.',
    sourceType: 'RSS',
    itemCount: 12,
    ...overrides,
  };
}

function item(overrides: Partial<PodcastListItem> = {}): PodcastListItem {
  return {
    id: 'p1',
    title: 'Clean Architecture in Practice',
    sourceId: 's1',
    sourceName: 'SE Radio',
    contentDate: '2026-11-20T10:00:00Z',
    mediaType: 'AUDIO',
    thumbnailUrl: null,
    durationSeconds: 3540,
    bookmarked: false,
    ...overrides,
  };
}

async function settle(fixture: { whenStable(): Promise<unknown> }): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
  }
}

function button(el: HTMLElement, text: string): HTMLButtonElement {
  return [...el.querySelectorAll('button')].find((b) => b.textContent?.includes(text))!;
}

describe('Learner content source pages', () => {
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

  describe('Content sources list', () => {
    it('lists sources with name, type, episode count, description and an explore link', async () => {
      const fixture = TestBed.createComponent(SourcesPage);
      await settle(fixture);
      const req = http.expectOne('/api/v1/sources/search');
      expect(req.request.body).toEqual({ page: 0 });
      req.flush(
        ok(
          page([
            source(),
            source({
              id: 's2',
              name: 'Java Talks',
              sourceType: 'YOUTUBE_CHANNEL',
              itemCount: 1,
              description: null,
            }),
          ]),
        ),
      );
      await settle(fixture);
      const el = fixture.nativeElement as HTMLElement;

      const rows = el.querySelectorAll('.source-row');
      expect(rows.length).toBe(2);
      expect(rows[0].textContent).toContain('SE Radio');
      expect(rows[0].textContent).toContain('Podcast feed');
      expect(rows[0].textContent).toContain('12 episodes');
      expect(rows[0].textContent).toContain('Interviews with software engineers.');
      expect(rows[1].textContent).toContain('YouTube channel');
      expect(rows[1].textContent).toContain('1 episode');
      expect(rows[1].querySelector('.source-row__description')).toBeNull();
      const explore = [...rows[0].querySelectorAll('a')].find((a) =>
        a.textContent?.includes('Explore'),
      )!;
      expect(explore.getAttribute('href')).toBe('/sources/s1');
    });

    it('filters by keyword', async () => {
      const fixture = TestBed.createComponent(SourcesPage);
      await settle(fixture);
      http.expectOne('/api/v1/sources/search').flush(ok(page([source()])));
      await settle(fixture);
      const el = fixture.nativeElement as HTMLElement;

      const keyword = el.querySelector<HTMLInputElement>('#sources-keyword')!;
      keyword.value = ' radio ';
      keyword.dispatchEvent(new Event('input'));
      button(el, 'Filter').click();
      await settle(fixture);

      const req = http.expectOne('/api/v1/sources/search');
      expect(req.request.body).toEqual({ keyword: 'radio', page: 0 });
      req.flush(ok(page([])));
      await settle(fixture);
      expect(el.querySelector('.empty-state')?.textContent).toContain('No content sources found');
    });
  });

  describe('Content source page', () => {
    async function open() {
      const fixture = TestBed.createComponent(SourcePage);
      fixture.componentRef.setInput('id', 's1');
      await settle(fixture);
      return fixture;
    }

    it('shows the source and its podcasts as common list items', async () => {
      const fixture = await open();
      const details = http.expectOne('/api/v1/sources/details');
      expect(details.request.body).toEqual({ sourceId: 's1' });
      details.flush(ok(source()));
      await settle(fixture);
      const podcasts = http.expectOne('/api/v1/podcasts/search');
      expect(podcasts.request.body).toEqual({ sourceId: 's1', page: 0 });
      podcasts.flush(ok(page([item(), item({ id: 'p2', title: 'A talk', mediaType: 'VIDEO' })])));
      await settle(fixture);
      const el = fixture.nativeElement as HTMLElement;

      expect(el.querySelector('h1')?.textContent).toContain('SE Radio');
      expect(el.querySelector('.source-header__description')?.textContent).toContain(
        'Interviews with software engineers.',
      );
      const rows = el.querySelectorAll('.podcast-row');
      expect(rows.length).toBe(2);
      expect(rows[0].textContent).toContain('Clean Architecture in Practice');
      expect(rows[0].textContent).toContain('59 min');
      expect(rows[1].textContent).toContain('Video');
    });

    it('pages through the podcasts', async () => {
      const fixture = await open();
      http.expectOne('/api/v1/sources/details').flush(ok(source()));
      await settle(fixture);
      http.expectOne('/api/v1/podcasts/search').flush(ok(page([item()], { totalItems: 45 })));
      await settle(fixture);
      const el = fixture.nativeElement as HTMLElement;

      button(el, 'Next').click();
      const req = http.expectOne('/api/v1/podcasts/search');
      expect(req.request.body).toEqual({ sourceId: 's1', page: 1 });
      req.flush(ok(page([item({ id: 'p21' })], { page: 1, totalItems: 45 })));
      await settle(fixture);
      expect(el.querySelector('.pager')?.textContent).toContain('Page 2 of 3');
    });

    it('shows a not-found state for an unknown or inactive source', async () => {
      const fixture = await open();
      http.expectOne('/api/v1/sources/details').flush(
        {
          success: false,
          data: null,
          errorType: 'NOT_FOUND',
          messages: ['Content source not found.'],
          validationErrors: [],
        },
        { status: 404, statusText: 'Not Found' },
      );
      await settle(fixture);

      expect(
        (fixture.nativeElement as HTMLElement).querySelector('.empty-state')?.textContent,
      ).toContain('Content source not found');
      http.expectNone('/api/v1/podcasts/search');
    });
  });
});
