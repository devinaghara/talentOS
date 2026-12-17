import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { provideApiConfiguration } from '../../api/api-configuration';
import { AuthStore } from './auth-store';

const ME = {
  id: 'u1',
  email: 'asha@acme.com',
  firstName: 'Asha',
  lastName: 'Verma',
  role: 'ORG_ADMIN',
  status: 'ACTIVE',
  permissions: ['USER_VIEW', 'JOB_VIEW'],
  organization: { id: 'o1', name: 'Acme', slug: 'acme', status: 'ACTIVE' },
};

describe('AuthStore', () => {
  let store: AuthStore;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter([]),
        provideApiConfiguration(''),
      ],
    });
    store = TestBed.inject(AuthStore);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('logs in, keeps the access token in memory and loads the user and permissions', async () => {
    const done = store.login('asha@acme.com', 'secret-pass');
    const loginCall = http.expectOne('/api/v1/auth/login');
    expect(loginCall.request.body).toEqual({ email: 'asha@acme.com', password: 'secret-pass' });
    loginCall.flush({ accessToken: 'access-1', tokenType: 'Bearer', expiresIn: 900 });
    await Promise.resolve();
    http.expectOne('/api/v1/auth/me').flush(ME);
    await done;

    expect(store.accessToken()).toBe('access-1');
    expect(store.isAuthenticated()).toBe(true);
    expect(store.hasPermission('USER_VIEW')).toBe(true);
    expect(store.hasPermission('USER_MANAGE')).toBe(false);
  });

  it('sends only ONE refresh request when several callers need a new token at once', () => {
    const tokens: string[] = [];
    store.refresh().subscribe((t) => tokens.push(t));
    store.refresh().subscribe((t) => tokens.push(t));

    const calls = http.match('/api/v1/auth/refresh');
    expect(calls).toHaveLength(1);
    expect(calls[0].request.body).toBeNull(); // the token rides in the HttpOnly cookie, never in the body
    calls[0].flush({ accessToken: 'access-2', tokenType: 'Bearer', expiresIn: 900 });

    expect(tokens).toEqual(['access-2', 'access-2']);
    // Once finished, the next refresh is a new request (a rotated cookie can't be replayed from cache).
    store.refresh().subscribe();
    http.expectOne('/api/v1/auth/refresh').flush({ accessToken: 'access-3' });
    expect(store.accessToken()).toBe('access-3');
  });

  it('restoreSession: no valid cookie means simply logged out, without throwing', async () => {
    const done = store.restoreSession();
    http
      .expectOne('/api/v1/auth/refresh')
      .flush({ code: 'UNAUTHORIZED' }, { status: 401, statusText: 'Unauthorized' });
    await expect(done).resolves.toBeUndefined();
    expect(store.isAuthenticated()).toBe(false);
    expect(store.accessToken()).toBeNull();
  });

  it('logout clears the session locally even when the server call fails', async () => {
    const navigate = vi.spyOn(TestBed.inject(Router), 'navigateByUrl').mockResolvedValue(true);
    const done = store.logout();
    http.expectOne('/api/v1/auth/logout').error(new ProgressEvent('offline'));
    await done;
    expect(store.isAuthenticated()).toBe(false);
    expect(navigate).toHaveBeenCalledWith('/login');
  });
});
