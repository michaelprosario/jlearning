import { Service, inject } from '@angular/core';
import { ApiClient } from '../../../core/api/api-client';
import { ApiResult, PageResult } from '../../../core/api/api.models';
import { OpmlImportPreview } from './opml-import/opml-import.models';
import {
  ContentSource,
  ContentSourceInput,
  SearchContentSourcesQuery,
  SourceType,
  ValidatedFeed,
} from './content-source.models';

const BASE = '/admin/content-sources';

/** ADM-01 and ADM-04 operations. Each method posts one named command or query. */
@Service()
export class ContentSourcesApi {
  private readonly api = inject(ApiClient);

  search(query: SearchContentSourcesQuery): Promise<ApiResult<PageResult<ContentSource>>> {
    return this.api.post(`${BASE}/search`, {
      keyword: query.keyword || null,
      sourceType: query.sourceType || null,
      status: query.status || null,
      page: query.page ?? 0,
      pageSize: query.pageSize ?? 20,
    });
  }

  get(id: string): Promise<ApiResult<ContentSource>> {
    return this.api.post(`${BASE}/get`, { id });
  }

  validateFeed(
    sourceType: SourceType | '',
    feedLocator: string,
    autoDetectType: boolean,
  ): Promise<ApiResult<ValidatedFeed>> {
    return this.api.post(`${BASE}/validate-feed`, {
      sourceType: sourceType || null,
      feedLocator,
      autoDetectType,
    });
  }

  /**
   * ADM-01 add. The OPML import (ADM-04) passes `startIngestion: false` so a batch doesn't ask for
   * one ingestion run per source.
   */
  add(
    input: ContentSourceInput,
    options: { startIngestion?: boolean } = {},
  ): Promise<ApiResult<ContentSource>> {
    return this.api.post(`${BASE}/add`, {
      ...toCommand(input),
      startIngestion: options.startIngestion ?? null,
    });
  }

  /** ADM-04: parse pasted OPML and classify its feeds. Nothing is fetched or saved. */
  previewOpml(opml: string): Promise<ApiResult<OpmlImportPreview>> {
    return this.api.post(`${BASE}/preview-opml`, { opml });
  }

  update(id: string, input: ContentSourceInput): Promise<ApiResult<ContentSource>> {
    return this.api.post(`${BASE}/update`, { id, ...toCommand(input) });
  }

  deactivate(id: string): Promise<ApiResult<ContentSource>> {
    return this.api.post(`${BASE}/deactivate`, { id });
  }

  reactivate(id: string): Promise<ApiResult<ContentSource>> {
    return this.api.post(`${BASE}/reactivate`, { id });
  }

  setIngestionEnabled(id: string, enabled: boolean): Promise<ApiResult<ContentSource>> {
    return this.api.post(`${BASE}/set-ingestion-enabled`, { id, enabled });
  }
}

function toCommand(input: ContentSourceInput) {
  return {
    name: input.name,
    description: input.description || null,
    sourceType: input.autoDetectType ? null : input.sourceType || null,
    feedLocator: input.feedLocator,
    ingestionEnabled: input.ingestionEnabled,
    autoDetectType: input.autoDetectType,
  };
}
