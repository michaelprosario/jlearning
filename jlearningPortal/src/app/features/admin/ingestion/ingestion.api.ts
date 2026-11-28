import { Service, inject } from '@angular/core';
import { ApiClient } from '../../../core/api/api-client';
import { ApiResult, PageResult } from '../../../core/api/api.models';
import { IngestionRun, IngestionRunSummary } from './ingestion.models';

const BASE = '/admin/ingestion';

/** ADM-03 operations. */
@Service()
export class IngestionApi {
  private readonly api = inject(ApiClient);

  /** Starts a run for one source, or for every active source when `sourceId` is omitted. */
  trigger(sourceId?: string): Promise<ApiResult<IngestionRun>> {
    return this.api.post(`${BASE}/trigger`, { sourceId: sourceId ?? null });
  }

  runs(page = 0, pageSize = 20): Promise<ApiResult<PageResult<IngestionRunSummary>>> {
    return this.api.post(`${BASE}/runs`, { page, pageSize });
  }

  runDetails(runId: string): Promise<ApiResult<IngestionRun>> {
    return this.api.post(`${BASE}/run-details`, { runId });
  }
}
