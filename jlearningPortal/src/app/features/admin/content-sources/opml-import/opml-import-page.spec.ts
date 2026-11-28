import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { ApiResult } from '../../../../core/api/api.models';
import { ContentSourcesApi } from '../content-sources.api';
import { OpmlImportPreview } from './opml-import.models';
import { OpmlImportPage } from './opml-import-page';

const previewResult: ApiResult<OpmlImportPreview> = {
  success: true,
  data: {
    documentTitle: 'My feeds',
    rows: [
      {
        index: 0,
        name: 'Java Pub House',
        description: null,
        feedUrl: 'https://example.com/java.xml',
        detectedType: null,
        status: 'READY',
        message: null,
      },
      {
        index: 1,
        name: 'Old feed',
        description: null,
        feedUrl: 'https://example.com/old.xml',
        detectedType: null,
        status: 'ALREADY_REGISTERED',
        message: 'This feed is already registered as a content source.',
      },
    ],
    counts: {
      total: 2,
      ready: 1,
      nameTaken: 0,
      alreadyRegistered: 1,
      duplicateInFile: 0,
      invalid: 0,
    },
  },
  errorType: null,
  messages: ['Found 2 feeds: 1 ready to import.'],
  validationErrors: [],
};

async function settle(fixture: { whenStable(): Promise<unknown> }): Promise<void> {
  for (let i = 0; i < 3; i++) {
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
  }
}

describe('OpmlImportPage', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [OpmlImportPage],
      providers: [
        provideRouter([]),
        {
          provide: ContentSourcesApi,
          useValue: { previewOpml: async () => previewResult, add: async () => previewResult },
        },
      ],
    }).compileComponents();
  });

  it('marks the current step and starts with a labelled text box', async () => {
    const fixture = TestBed.createComponent(OpmlImportPage);
    await settle(fixture);
    const el = fixture.nativeElement as HTMLElement;

    expect(el.querySelector('h1')?.textContent).toContain('Import from OPML');
    expect(el.querySelector('[aria-current="step"]')?.textContent).toContain('Paste');
    expect(el.querySelector('label[for="opml-text"]')).not.toBeNull();
  });

  it('lists the entries after Review entries, with named Remove buttons', async () => {
    const fixture = TestBed.createComponent(OpmlImportPage);
    await settle(fixture);
    const el = fixture.nativeElement as HTMLElement;

    const text = el.querySelector<HTMLTextAreaElement>('#opml-text')!;
    text.value = '<opml/>';
    text.dispatchEvent(new Event('input'));
    el.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    await settle(fixture);

    expect(el.querySelector('[aria-current="step"]')?.textContent).toContain('Review');
    expect(el.querySelectorAll('.opml-row')).toHaveLength(2);
    expect(el.querySelector('button[aria-label="Remove Java Pub House"]')).not.toBeNull();
    expect(el.querySelector('button[aria-label="Restore Old feed"]')).not.toBeNull();
    const importButton = [...el.querySelectorAll('button')].find((b) =>
      b.textContent?.includes('Import 1 source'),
    );
    expect(importButton?.disabled).toBe(false);
    expect(document.activeElement?.id).toBe('opml-step-heading');
  });
});
