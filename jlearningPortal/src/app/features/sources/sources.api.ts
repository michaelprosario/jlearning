import { Service, inject } from '@angular/core';
import { ApiClient } from '../../core/api/api-client';
import { ApiResult, PageResult } from '../../core/api/api.models';
import { PodcastListItem } from '../podcasts/podcast.models';
import { LearnerSource, SearchSourcesQuery } from './source.models';

/** Learner browsing of active content sources and their podcasts. */
@Service()
export class SourcesApi {
  private readonly api = inject(ApiClient);

  search(query: SearchSourcesQuery = {}): Promise<ApiResult<PageResult<LearnerSource>>> {
    return this.api.post('/sources/search', query);
  }

  details(sourceId: string): Promise<ApiResult<LearnerSource>> {
    return this.api.post('/sources/details', { sourceId });
  }

  podcasts(sourceId: string, page = 0): Promise<ApiResult<PageResult<PodcastListItem>>> {
    return this.api.post('/podcasts/search', { sourceId, page });
  }
}
