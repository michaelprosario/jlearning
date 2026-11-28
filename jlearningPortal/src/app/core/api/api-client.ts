import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Service, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ApiResult } from './api.models';

const API_BASE = '/api/v1';

/**
 * Thin client for the CQRS-style API: every operation is a POST of a command or query.
 * Failures are returned as `ApiResult` values (never thrown) so callers handle one shape.
 */
@Service()
export class ApiClient {
  private readonly http = inject(HttpClient);

  async post<T>(path: string, body: unknown = {}): Promise<ApiResult<T>> {
    try {
      return await firstValueFrom(this.http.post<ApiResult<T>>(`${API_BASE}${path}`, body));
    } catch (error: unknown) {
      return toApiResult<T>(error);
    }
  }
}

function isApiResult(value: unknown): value is ApiResult<unknown> {
  return typeof value === 'object' && value !== null && 'success' in value && 'messages' in value;
}

function toApiResult<T>(error: unknown): ApiResult<T> {
  if (error instanceof HttpErrorResponse && isApiResult(error.error)) {
    return error.error as ApiResult<T>;
  }
  const offline = error instanceof HttpErrorResponse && error.status === 0;
  return {
    success: false,
    data: null,
    errorType: 'UNEXPECTED',
    messages: [
      offline
        ? "Can't reach the jLearning server. Check your connection and try again."
        : 'Something went wrong. Please try again.',
    ],
    validationErrors: [],
  };
}
