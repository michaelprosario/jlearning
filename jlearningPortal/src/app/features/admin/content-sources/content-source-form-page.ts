import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormField, form, maxLength, required, submit } from '@angular/forms/signals';
import { Router, RouterLink } from '@angular/router';
import { firstMessage } from '../../../core/api/api.models';
import { FieldError } from '../../../shared/field-error';
import { serverErrors } from '../../../shared/form-errors';
import {
  ContentSource,
  ContentSourceInput,
  SOURCE_TYPES,
  SOURCE_TYPE_LABELS,
  SourceType,
  ValidatedFeed,
} from './content-source.models';
import { ContentSourcesApi } from './content-sources.api';

type TypeChoice = SourceType | 'AUTO';

interface SourceFormModel {
  name: string;
  description: string;
  sourceType: TypeChoice;
  feedLocator: string;
  ingestionEnabled: boolean;
}

const LOCATOR_HINTS: Record<TypeChoice, string> = {
  AUTO: 'A feed URL, or a YouTube channel or playlist ID or URL. The type is detected for you.',
  YOUTUBE_CHANNEL:
    'A channel ID starting with UC, or a channel URL such as https://www.youtube.com/@name.',
  YOUTUBE_PLAYLIST: 'A playlist ID, or a playlist URL containing list=…',
  RSS: 'An absolute http(s) URL to the RSS feed.',
  ATOM: 'An absolute http(s) URL to the Atom feed.',
};

/** ADM-01 add and edit, with feed validation and a preview of the 5 newest entries. */
@Component({
  selector: 'app-content-source-form-page',
  imports: [DatePipe, FormField, FieldError, RouterLink],
  templateUrl: './content-source-form-page.html',
})
export class ContentSourceFormPage implements OnInit {
  private readonly api = inject(ContentSourcesApi);
  private readonly router = inject(Router);

  /** Route parameter; absent when adding. */
  readonly id = input<string>();

  protected readonly typeLabels = SOURCE_TYPE_LABELS;
  protected readonly types = SOURCE_TYPES;
  protected readonly isEdit = computed(() => !!this.id());

  protected readonly model = signal<SourceFormModel>({
    name: '',
    description: '',
    sourceType: 'AUTO',
    feedLocator: '',
    ingestionEnabled: true,
  });

  protected readonly sourceForm = form(this.model, (path) => {
    required(path.name, { message: 'Enter a name.' });
    maxLength(path.name, 120, { message: 'Name must be at most 120 characters.' });
    maxLength(path.description, 2000, { message: 'Description must be at most 2000 characters.' });
    required(path.feedLocator, { message: 'Enter a feed URL, or a YouTube channel or playlist.' });
  });

  protected readonly loaded = signal<ContentSource | null>(null);
  protected readonly loadError = signal<string | null>(null);
  protected readonly formError = signal<string | null>(null);

  protected readonly validating = signal(false);
  protected readonly preview = signal<ValidatedFeed | null>(null);
  protected readonly previewError = signal<string | null>(null);
  private readonly previewKey = signal<string | null>(null);

  protected readonly locatorHint = computed(() => LOCATOR_HINTS[this.model().sourceType]);
  /** The preview only counts while the type and locator it was made for are unchanged. */
  protected readonly previewIsCurrent = computed(
    () => this.preview() !== null && this.previewKey() === this.feedKey(),
  );

  async ngOnInit(): Promise<void> {
    const id = this.id();
    if (!id) {
      return;
    }
    const result = await this.api.get(id);
    if (!result.success || !result.data) {
      this.loadError.set(firstMessage(result, 'Content source not found.'));
      return;
    }
    const source = result.data;
    this.loaded.set(source);
    this.model.set({
      name: source.name,
      description: source.description ?? '',
      sourceType: source.sourceType,
      feedLocator: source.feedLocator,
      ingestionEnabled: source.ingestionEnabled,
    });
  }

  protected async validateFeed(): Promise<void> {
    this.sourceForm.feedLocator().markAsTouched();
    const { sourceType, feedLocator } = this.model();
    if (!feedLocator.trim()) {
      return;
    }
    this.validating.set(true);
    this.previewError.set(null);
    const auto = sourceType === 'AUTO';
    const result = await this.api.validateFeed(auto ? '' : sourceType, feedLocator, auto);
    this.validating.set(false);
    if (result.success && result.data) {
      this.preview.set(result.data);
      this.previewKey.set(this.feedKey());
      this.prefillEmptyDetails(result.data);
    } else {
      this.preview.set(null);
      this.previewError.set(
        result.validationErrors[0]?.message ??
          firstMessage(result, 'The feed could not be validated.'),
      );
    }
  }

  /** Copies the feed's title and description into the form, replacing what is there. */
  protected useFeedDetails(): void {
    const feed = this.preview();
    if (!feed) {
      return;
    }
    this.model.update((m) => ({
      ...m,
      name: feed.feedTitle ?? m.name,
      description: feed.feedDescription ?? m.description,
    }));
  }

  protected async onSubmit(event: Event): Promise<void> {
    event.preventDefault();
    this.formError.set(null);
    await submit(this.sourceForm, async (f) => {
      const m = this.model();
      const input: ContentSourceInput = {
        name: m.name,
        description: m.description,
        sourceType: m.sourceType === 'AUTO' ? '' : m.sourceType,
        feedLocator: m.feedLocator,
        ingestionEnabled: m.ingestionEnabled,
        autoDetectType: m.sourceType === 'AUTO',
      };
      const id = this.id();
      const result = id ? await this.api.update(id, input) : await this.api.add(input);
      if (!result.success) {
        if (result.validationErrors.length === 0) {
          this.formError.set(firstMessage(result));
          return undefined;
        }
        return serverErrors(f, result);
      }
      await this.router.navigateByUrl('/admin/content-sources', {
        state: {
          notice: firstMessage(result, id ? 'Content source updated.' : 'Content source added.'),
        },
      });
      return undefined;
    });
  }

  private prefillEmptyDetails(feed: ValidatedFeed): void {
    this.model.update((m) => ({
      ...m,
      name: m.name.trim() ? m.name : (feed.feedTitle ?? ''),
      description: m.description.trim() ? m.description : (feed.feedDescription ?? ''),
    }));
  }

  private feedKey(): string {
    const { sourceType, feedLocator } = this.model();
    return `${sourceType}|${feedLocator.trim()}`;
  }
}
