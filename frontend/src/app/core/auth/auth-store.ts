import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, finalize, firstValueFrom, map, shareReplay, tap } from 'rxjs';

import { ApiConfiguration } from '../../api/api-configuration';
import { login } from '../../api/fn/auth/login';
import { logout } from '../../api/fn/auth/logout';
import { me } from '../../api/fn/auth/me';
import { refresh } from '../../api/fn/auth/refresh';
import { CurrentUserResponse } from '../../api/models';
import { Permission } from './permissions';

/**
 * The browser side of the session.
 *
 * - The access token (15 min) lives only in memory: a page reload loses it on purpose.
 * - The refresh token lives in the HttpOnly `talentos_refresh` cookie, which this code can never read.
 *   The browser sends it by itself to /api/v1/auth/refresh and /logout (same origin, thanks to the proxy).
 * - So "restore the session after a reload" = call /refresh and see whether the cookie still works.
 *
 * Permissions from /auth/me only decide what the UI shows. The API checks every request again.
 */
@Injectable({ providedIn: 'root' })
export class AuthStore {
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  private readonly rootUrl = inject(ApiConfiguration).rootUrl;

  private readonly token = signal<string | null>(null);
  private readonly currentUser = signal<CurrentUserResponse | null>(null);
  /** Single-flight: concurrent 401s share ONE refresh call (a second call would replay a rotated token = theft alarm). */
  private refreshInFlight: Observable<string> | null = null;

  readonly user = this.currentUser.asReadonly();
  readonly isAuthenticated = computed(() => this.currentUser() !== null);
  readonly permissions = computed(() => new Set<Permission>(this.currentUser()?.permissions ?? []));

  accessToken(): string | null {
    return this.token();
  }

  hasPermission(permission: Permission): boolean {
    return this.permissions().has(permission);
  }

  async login(email: string, password: string): Promise<void> {
    const response = await firstValueFrom(
      login(this.http, this.rootUrl, { body: { email, password } }),
    );
    this.token.set(response.body.accessToken ?? null);
    await this.loadCurrentUser();
  }

  /** Emits the new access token. Errors (401) when the cookie is missing, expired or revoked. */
  refresh(): Observable<string> {
    this.refreshInFlight ??= refresh(this.http, this.rootUrl).pipe(
      map((response) => response.body.accessToken ?? ''),
      tap((accessToken) => this.token.set(accessToken)),
      finalize(() => (this.refreshInFlight = null)),
      shareReplay({ bufferSize: 1, refCount: false }),
    );
    return this.refreshInFlight;
  }

  /** Runs once at start-up (see app.config.ts). Never throws: no valid cookie simply means "logged out". */
  async restoreSession(): Promise<void> {
    try {
      await firstValueFrom(this.refresh());
      await this.loadCurrentUser();
    } catch {
      this.clear();
    }
  }

  async logout(): Promise<void> {
    try {
      await firstValueFrom(logout(this.http, this.rootUrl)); // revokes the session and clears the cookie
    } catch {
      // Logging out locally must work even if the server is unreachable.
    } finally {
      this.clear();
      await this.router.navigateByUrl('/login');
    }
  }

  /** Called by the interceptor when a refresh fails: the session is over, back to login (and back here after). */
  sessionExpired(): void {
    const returnUrl = this.router.url;
    this.clear();
    void this.router.navigate(['/login'], {
      queryParams: returnUrl && returnUrl !== '/' ? { returnUrl } : {},
    });
  }

  async loadCurrentUser(): Promise<void> {
    const response = await firstValueFrom(me(this.http, this.rootUrl));
    this.currentUser.set(response.body);
  }

  private clear(): void {
    this.token.set(null);
    this.currentUser.set(null);
  }
}
