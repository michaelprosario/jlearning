import { Component } from '@angular/core';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { BookmarksPage } from './bookmarks-page';
import { PodcastDetailsPage } from './podcast-details-page';
import { PodcastDetails, PodcastListItem, formatDuration } from './podcast.models';
import { RecentPage } from './recent-page';
import { SearchPage } from './search-page';
import { PortalConfigService } from '../../core/portal/portal-config.service';

@Component({ template: '' })
class Blank {}

const ok = <T>(data: T, messages: string[] = []) => ({
  success: true,
  data,
  errorType: null,
  messages,
  validationErrors: [],
});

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

const page = (
  items: PodcastListItem[],
  extra: Partial<{ page: number; totalItems: number }> = {},
) => ({
  items,
  page: 0,
  pageSize: 20,
  totalItems: items.length,
  ...extra,
});

function details(overrides: Partial<PodcastDetails> = {}): PodcastDetails {
  return {
    id: 'p1',
    title: 'Clean Architecture in Practice',
    sourceId: 's1',
    sourceName: 'SE Radio',
    contentDate: '2026-11-20T10:00:00Z',
    description: '<p>We discuss <strong>boundaries</strong>.</p>',
    mediaType: 'AUDIO',
    player: { type: 'AUDIO', src: 'https://cdn.example.com/ep.mp3', mimeType: 'audio/mpeg' },
    originalUrl: 'https://example.com/episodes/600',
    thumbnailUrl: null,
    durationSeconds: 3540,
    tags: ['architecture', 'java'],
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

describe('Learner podcast pages', () => {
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

  describe('Recent podcasts (LRN-04)', () => {
    it('shows the common list item for each podcast', async () => {
      const fixture = TestBed.createComponent(RecentPage);
      const req = http.expectOne('/api/v1/podcasts/recent');
      expect(req.request.body).toEqual({ page: 0, pageSize: 20 });
      req.flush(ok(page([item(), item({ id: 'p2', title: 'A talk', mediaType: 'VIDEO' })])));
      await settle(fixture);
      const el = fixture.nativeElement as HTMLElement;

      const rows = el.querySelectorAll('.podcast-row');
      expect(rows.length).toBe(2);
      expect(rows[0].textContent).toContain('Clean Architecture in Practice');
      expect(rows[0].textContent).toContain('SE Radio');
      expect(rows[0].textContent).toContain('Nov 20, 2026');
      expect(rows[0].textContent).toContain('Audio');
      expect(rows[0].textContent).toContain('59 min');
      expect(rows[1].textContent).toContain('Video');
      const explore = [...rows[0].querySelectorAll('a')].find((a) =>
        a.textContent?.includes('Explore details'),
      )!;
      expect(explore.getAttribute('href')).toBe('/podcasts/p1');
      expect(explore.getAttribute('aria-label')).toBe(
        'Explore details of Clean Architecture in Practice',
      );
    });

    it('toggles a bookmark and shows the new state', async () => {
      const fixture = TestBed.createComponent(RecentPage);
      http.expectOne('/api/v1/podcasts/recent').flush(ok(page([item()])));
      await settle(fixture);
      const el = fixture.nativeElement as HTMLElement;

      const toggle = button(el, 'Bookmark');
      expect(toggle.getAttribute('aria-pressed')).toBe('false');
      toggle.click();
      const req = http.expectOne('/api/v1/bookmarks/add');
      expect(req.request.body).toEqual({ podcastId: 'p1' });
      req.flush(ok({ podcastId: 'p1', bookmarked: true }, ['Bookmarked.']));
      await settle(fixture);

      const after = button(el, 'Bookmarked');
      expect(after.getAttribute('aria-pressed')).toBe('true');

      after.click();
      http
        .expectOne('/api/v1/bookmarks/remove')
        .flush(ok({ podcastId: 'p1', bookmarked: false }, ['Bookmark removed.']));
      await settle(fixture);
      expect(button(el, 'Bookmark').getAttribute('aria-pressed')).toBe('false');
    });

    it('shows an empty state instead of a blank page', async () => {
      const fixture = TestBed.createComponent(RecentPage);
      http.expectOne('/api/v1/podcasts/recent').flush(ok(page([])));
      await settle(fixture);

      expect(
        (fixture.nativeElement as HTMLElement).querySelector('.empty-state')?.textContent,
      ).toContain('No podcasts yet');
    });

    it('pages through the list', async () => {
      const fixture = TestBed.createComponent(RecentPage);
      http.expectOne('/api/v1/podcasts/recent').flush(ok(page([item()], { totalItems: 45 })));
      await settle(fixture);
      const el = fixture.nativeElement as HTMLElement;
      expect(el.querySelector('.pager')?.textContent).toContain('Page 1 of 3');

      button(el, 'Next').click();
      const req = http.expectOne('/api/v1/podcasts/recent');
      expect(req.request.body).toEqual({ page: 1, pageSize: 20 });
      req.flush(ok(page([item({ id: 'p21' })], { page: 1, totalItems: 45 })));
      await settle(fixture);
      expect(el.querySelector('.pager')?.textContent).toContain('Page 2 of 3');
    });
  });

  describe('Search (LRN-03)', () => {
    it('searches by keyword and media type', async () => {
      const fixture = TestBed.createComponent(SearchPage);
      await settle(fixture);
      const el = fixture.nativeElement as HTMLElement;
      http.expectNone('/api/v1/podcasts/search');

      const keyword = el.querySelector<HTMLInputElement>('#search-keyword')!;
      keyword.value = ' dependency injection ';
      keyword.dispatchEvent(new Event('input'));
      const media = el.querySelector<HTMLSelectElement>('#search-media')!;
      media.value = 'VIDEO';
      media.dispatchEvent(new Event('input'));
      media.dispatchEvent(new Event('change'));
      button(el, 'Search').click();
      await settle(fixture);

      const req = http.expectOne('/api/v1/podcasts/search');
      expect(req.request.body).toEqual({
        keyword: 'dependency injection',
        mediaType: 'VIDEO',
        page: 0,
      });
      req.flush(ok(page([item({ mediaType: 'VIDEO' })])));
      await settle(fixture);
      expect(el.querySelectorAll('.podcast-row').length).toBe(1);
      expect(el.textContent).toContain('1 podcast found');
    });

    it('explains when nothing matches', async () => {
      const fixture = TestBed.createComponent(SearchPage);
      fixture.componentRef.setInput('q', 'cobol');
      await settle(fixture);
      http
        .expectOne('/api/v1/podcasts/search')
        .flush(
          ok(page([]), ['No podcasts found. Try fewer or broader keywords, or remove a filter.']),
        );
      await settle(fixture);
      const empty = (fixture.nativeElement as HTMLElement).querySelector('.empty-state')!;

      expect(empty.textContent).toContain('No podcasts found');
      expect(empty.textContent).toContain('broader keywords');
    });

    it('filters by source when opened from a details page', async () => {
      const fixture = TestBed.createComponent(SearchPage);
      fixture.componentRef.setInput('sourceId', 's1');
      fixture.componentRef.setInput('source', 'SE Radio');
      await settle(fixture);
      const req = http.expectOne('/api/v1/podcasts/search');
      expect(req.request.body).toEqual({ sourceId: 's1', page: 0 });
      req.flush(ok(page([item()])));
      await settle(fixture);

      expect(
        (fixture.nativeElement as HTMLElement).querySelector('.filter-chip')?.textContent,
      ).toContain('SE Radio');
    });
  });

  describe('Search by meaning (LRN-03 semantic)', () => {
    it('hides the choice when the server has semantic search off', async () => {
      const fixture = TestBed.createComponent(SearchPage);
      await settle(fixture);

      expect((fixture.nativeElement as HTMLElement).querySelector('#search-mode')).toBeNull();
    });

    it('searches by meaning when the learner chooses it', async () => {
      TestBed.inject(PortalConfigService).load();
      http.expectOne('/api/v1/portal-config').flush({ name: 'jLearning', semanticSearch: true });
      await Promise.resolve();
      const fixture = TestBed.createComponent(SearchPage);
      await settle(fixture);
      const el = fixture.nativeElement as HTMLElement;

      const keyword = el.querySelector<HTMLInputElement>('#search-keyword')!;
      keyword.value = 'wiring objects together';
      keyword.dispatchEvent(new Event('input'));
      const mode = el.querySelector<HTMLSelectElement>('#search-mode')!;
      mode.value = 'SEMANTIC';
      mode.dispatchEvent(new Event('input'));
      mode.dispatchEvent(new Event('change'));
      button(el, 'Search').click();
      await settle(fixture);

      const req = http.expectOne('/api/v1/podcasts/search');
      expect(req.request.body).toEqual({ keyword: 'wiring objects together', mode: 'SEMANTIC', page: 0 });
      req.flush(ok(page([item()])));
      await settle(fixture);
      expect(el.querySelector('.podcast-list')?.getAttribute('aria-label')).toContain('closest in meaning');
    });

    it('restores search by meaning from the URL', async () => {
      TestBed.inject(PortalConfigService).load();
      http.expectOne('/api/v1/portal-config').flush({ semanticSearch: true });
      await Promise.resolve();
      const fixture = TestBed.createComponent(SearchPage);
      fixture.componentRef.setInput('q', 'testing culture');
      fixture.componentRef.setInput('mode', 'semantic');
      await settle(fixture);

      const req = http.expectOne('/api/v1/podcasts/search');
      expect(req.request.body).toEqual({ keyword: 'testing culture', mode: 'SEMANTIC', page: 0 });
      req.flush(ok(page([])));
    });

    it('ignores mode=semantic in the URL when the server has it off', async () => {
      const fixture = TestBed.createComponent(SearchPage);
      fixture.componentRef.setInput('q', 'testing culture');
      fixture.componentRef.setInput('mode', 'semantic');
      await settle(fixture);

      const req = http.expectOne('/api/v1/podcasts/search');
      expect(req.request.body).toEqual({ keyword: 'testing culture', page: 0 });
      req.flush(ok(page([])));
    });
  });

  describe('My bookmarks (LRN-07)', () => {
    it('removing a bookmark takes the item off the list', async () => {
      const fixture = TestBed.createComponent(BookmarksPage);
      http
        .expectOne('/api/v1/bookmarks/mine')
        .flush(
          ok(
            page([
              item({ bookmarked: true }),
              item({ id: 'p2', title: 'Other', bookmarked: true }),
            ]),
          ),
        );
      await settle(fixture);
      const el = fixture.nativeElement as HTMLElement;

      button(el, 'Bookmarked').click();
      http.expectOne('/api/v1/bookmarks/remove').flush(ok({ podcastId: 'p1', bookmarked: false }));
      await settle(fixture);
      http
        .expectOne('/api/v1/bookmarks/mine')
        .flush(ok(page([item({ id: 'p2', title: 'Other', bookmarked: true })])));
      await settle(fixture);

      expect(el.querySelectorAll('.podcast-row').length).toBe(1);
      expect(el.querySelector('[role="status"]')?.textContent).toContain(
        'Removed “Clean Architecture in Practice” from your bookmarks.',
      );
    });

    it('links to recent podcasts when there are no bookmarks', async () => {
      const fixture = TestBed.createComponent(BookmarksPage);
      http.expectOne('/api/v1/bookmarks/mine').flush(ok(page([])));
      await settle(fixture);
      const empty = (fixture.nativeElement as HTMLElement).querySelector('.empty-state')!;

      expect(empty.textContent).toContain('No bookmarks yet');
      expect(empty.querySelector('a')?.getAttribute('href')).toBe('/');
    });
  });

  describe('Podcast details (LRN-08)', () => {
    async function open(data: PodcastDetails | null, status = 200) {
      const fixture = TestBed.createComponent(PodcastDetailsPage);
      fixture.componentRef.setInput('id', 'p1');
      await settle(fixture);
      const req = http.expectOne('/api/v1/podcasts/details');
      expect(req.request.body).toEqual({ podcastId: 'p1' });
      if (data) {
        req.flush(ok(data));
      } else {
        req.flush(
          {
            success: false,
            data: null,
            errorType: 'NOT_FOUND',
            messages: ['Podcast not found.'],
            validationErrors: [],
          },
          { status, statusText: 'Not Found' },
        );
      }
      await settle(fixture);
      return fixture.nativeElement as HTMLElement;
    }

    it('shows the title, source, date, description, tags and an audio player', async () => {
      const el = await open(details());

      expect(el.querySelector('h1')?.textContent).toContain('Clean Architecture in Practice');
      const source = [...el.querySelectorAll('a')].find((a) =>
        a.textContent?.includes('SE Radio'),
      )!;
      expect(source.getAttribute('href')).toBe('/sources/s1');
      expect(el.textContent).toContain('November 20, 2026');
      expect(el.querySelector('.podcast-details__description strong')?.textContent).toBe(
        'boundaries',
      );
      expect(el.querySelector('audio source')?.getAttribute('src')).toBe(
        'https://cdn.example.com/ep.mp3',
      );
      expect(el.querySelector('audio source')?.getAttribute('type')).toBe('audio/mpeg');
      expect(el.querySelectorAll('.tag-list li').length).toBe(2);
      const original = [...el.querySelectorAll('a')].find((a) =>
        a.textContent?.includes('Open original'),
      )!;
      expect(original.getAttribute('href')).toBe('https://example.com/episodes/600');
      expect(original.getAttribute('rel')).toBe('noopener noreferrer');
    });

    it('embeds YouTube videos', async () => {
      const el = await open(
        details({
          mediaType: 'VIDEO',
          player: {
            type: 'YOUTUBE',
            src: 'https://www.youtube.com/embed/dQw4w9WgXcQ',
            mimeType: null,
          },
        }),
      );

      const iframe = el.querySelector('iframe')!;
      expect(iframe.getAttribute('src')).toBe('https://www.youtube.com/embed/dQw4w9WgXcQ');
      expect(iframe.getAttribute('title')).toBe('YouTube player: Clean Architecture in Practice');
    });

    it('never trusts a non-YouTube URL as an iframe source', async () => {
      const el = await open(
        details({
          player: { type: 'YOUTUBE', src: 'https://evil.example.com/embed/x', mimeType: null },
        }),
      );

      expect(el.querySelector('iframe')).toBeNull();
    });

    it('plays video enclosures in an HTML5 video player', async () => {
      const el = await open(
        details({
          mediaType: 'VIDEO',
          player: { type: 'VIDEO', src: 'https://cdn.example.com/ep.mp4', mimeType: 'video/mp4' },
        }),
      );

      expect(el.querySelector('video source')?.getAttribute('src')).toBe(
        'https://cdn.example.com/ep.mp4',
      );
    });

    it('offers only the original link when there is nothing to play', async () => {
      const el = await open(
        details({ mediaType: 'NONE', player: { type: 'NONE', src: null, mimeType: null } }),
      );

      expect(el.querySelector('audio, video, iframe')).toBeNull();
      expect(el.querySelector('.player')?.textContent).toContain("can't be played here");
      expect(el.textContent).toContain('Open original page');
    });

    it('bookmarks from the details page', async () => {
      const el = await open(details());

      button(el, 'Bookmark').click();
      http.expectOne('/api/v1/bookmarks/add').flush(ok({ podcastId: 'p1', bookmarked: true }));
      await new Promise((resolve) => setTimeout(resolve));
      await new Promise((resolve) => setTimeout(resolve));

      expect(button(el, 'Bookmarked').getAttribute('aria-pressed')).toBe('true');
    });

    it('shows "not found" for a missing or hidden podcast', async () => {
      const el = await open(null, 404);

      expect(el.querySelector('h1')?.textContent).toContain('Podcast not found');
    });
  });

  it('formats durations', () => {
    expect(formatDuration(null)).toBeNull();
    expect(formatDuration(42 * 60)).toBe('42 min');
    expect(formatDuration(3600)).toBe('1 h');
    expect(formatDuration(3900)).toBe('1 h 5 min');
  });
});
