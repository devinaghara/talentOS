import { HttpErrorResponse } from '@angular/common/http';

import { ApiErrorResponse } from '../../api/models';

/** Every API error has the same body (ApiErrorResponse); anything else is a network or server failure. */
export function apiError(error: unknown): ApiErrorResponse | null {
  if (
    error instanceof HttpErrorResponse &&
    error.error &&
    typeof error.error === 'object' &&
    'code' in error.error
  ) {
    return error.error as ApiErrorResponse;
  }
  return null;
}

export function errorMessage(
  error: unknown,
  fallback = 'Something went wrong. Please try again.',
): string {
  if (error instanceof HttpErrorResponse && error.status === 0) {
    return 'Cannot reach the server. Check your connection and try again.';
  }
  return apiError(error)?.message ?? fallback;
}

/** Validation errors keyed by field name, for showing them under the matching inputs. */
export function fieldErrors(error: unknown): Record<string, string> {
  const result: Record<string, string> = {};
  for (const fieldError of apiError(error)?.errors ?? []) {
    if (fieldError.field && fieldError.message && !(fieldError.field in result)) {
      result[fieldError.field] = fieldError.message;
    }
  }
  return result;
}
