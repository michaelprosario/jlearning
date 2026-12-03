import { Service, inject } from '@angular/core';
import { ApiClient } from '../../../core/api/api-client';
import { ApiResult, PageResult } from '../../../core/api/api.models';
import {
  IngestionLogEntry,
  IngestionLogQuery,
  IngestionRun,
  IngestionRunSummary,
} from './ingestion.models';

const BASE = '/admin/ingestion';

/** ADM-03 and ADM-05 operations. */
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

  /** ADM-05: the ingestion log, newest first. */
  searchLog(query: IngestionLogQuery): Promise<ApiResult<PageResult<IngestionLogEntry>>> {
    return this.api.post(`${BASE}/log`, {
      runId: query.runId ?? null,
      sourceId: query.sourceId ?? null,
      outcomes: query.outcomes?.length ? query.outcomes : null,
      trigger: query.trigger ?? null,
      runScope: query.runScope ?? null,
      from: query.from ?? null,
      to: query.to ?? null,
      page: query.page ?? 0,
      pageSize: query.pageSize ?? 20,
    });
  }
}
