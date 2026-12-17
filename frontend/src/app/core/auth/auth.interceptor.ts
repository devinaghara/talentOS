import { HttpErrorResponse, HttpInterceptorFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';

import { AuthStore } from './auth-store';

/**
 * Endpoints that never take a Bearer token (they are public in SecurityConfig). /auth/me is NOT here.
 * A 401 from these means "wrong password" or "bad cookie", never "access token expired".
 */
const PUBLIC_AUTH_PATHS = [
  '/api/v1/auth/login',
  '/api/v1/auth/register',
  '/api/v1/auth/refresh',
  '/api/v1/auth/logout',
  '/api/v1/auth/verify-email',
  '/api/v1/auth/password-reset',
];

function isPublic(url: string): boolean {
  const path = url.split('?')[0];
  return PUBLIC_AUTH_PATHS.some((prefix) => path === prefix || path.startsWith(prefix + '/'));
}

function withBearer(request: HttpRequest<unknown>, token: string): HttpRequest<unknown> {
  return request.clone({ setHeaders: { Authorization: `Bearer ${token}` } });
}

/**
 * Adds the access token to API calls. When one comes back 401 (token expired after 15 min), it refreshes
 * once and retries the request once. If the refresh itself fails, the session is over.
 */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!request.url.startsWith('/api/') || isPublic(request.url)) {
    return next(request);
  }
  const store = inject(AuthStore);
  const token = store.accessToken();
  if (!token) {
    return next(request);
  }

  return next(withBearer(request, token)).pipe(
    catchError((error: unknown) => {
      if (!(error instanceof HttpErrorResponse) || error.status !== 401) {
        return throwError(() => error);
      }
      return store.refresh().pipe(
        catchError(() => {
          store.sessionExpired();
          return throwError(() => error);
        }),
        // The retry goes straight to `next`: a second 401 is returned as is, never refreshed again (no loops).
        switchMap((freshToken) => next(withBearer(request, freshToken))),
      );
    }),
  );
};
