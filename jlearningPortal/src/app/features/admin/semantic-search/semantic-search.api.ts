import { Service, inject } from '@angular/core';
import { ApiClient } from '../../../core/api/api-client';
import { ApiResult } from '../../../core/api/api.models';
import {
  EmbeddingScope,
  EmbeddingStatus,
  PopulateEmbeddingsStarted,
  SemanticSearchQuery,
  SemanticSearchResult,
} from './semantic-search.models';

/** ADM-06 operations. */
@Service()
export class SemanticSearchApi {
  private readonly api = inject(ApiClient);

  status(): Promise<ApiResult<EmbeddingStatus>> {
    return this.api.post('/admin/embeddings/status', {});
  }

  /** Starts a background pass: items waiting for an embedding, or every item. */
  populate(scope: EmbeddingScope): Promise<ApiResult<PopulateEmbeddingsStarted>> {
    return this.api.post('/admin/embeddings/populate', { scope });
  }

  search(query: SemanticSearchQuery): Promise<ApiResult<SemanticSearchResult>> {
    return this.api.post('/admin/semantic-search/query', query);
  }
}
