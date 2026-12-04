/** Mirrors the backend `ApiResult` envelope returned by every endpoint. */
export type ErrorType =
  | 'VALIDATION'
  | 'NOT_FOUND'
  | 'CONFLICT'
  | 'UNAUTHORIZED'
  | 'FORBIDDEN'
  | 'LOCKED'
  | 'UNAVAILABLE'
  | 'UNEXPECTED';

export interface FieldError {
  readonly field: string;
  readonly message: string;
}

export interface ApiResult<T> {
  readonly success: boolean;
  readonly data: T | null;
  readonly errorType: ErrorType | null;
  readonly messages: readonly string[];
  readonly validationErrors: readonly FieldError[];
}

export interface PageResult<T> {
  readonly items: readonly T[];
  readonly page: number;
  readonly pageSize: number;
  readonly totalItems: number;
}

export function totalPages(page: PageResult<unknown>): number {
  return page.pageSize === 0 ? 0 : Math.ceil(page.totalItems / page.pageSize);
}

/** The first human-readable message of a failed result. */
export function firstMessage(
  result: ApiResult<unknown>,
  fallback = 'Something went wrong.',
): string {
  return result.messages[0] ?? fallback;
}
