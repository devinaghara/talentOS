import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Subject, throwError } from 'rxjs';

import { authInterceptor } from './auth.interceptor';
import { AuthStore } from './auth-store';

/** A hand-made AuthStore: the test decides what the token is and how a refresh ends. */
class FakeStore {
  token: string | null = 'old-token';
  refreshCalls = 0;
  refreshResult = new Subject<string>();
  sessionExpired = vi.fn();
  accessToken() {
    return this.token;
  }
  refresh() {
    this.refreshCalls++;
    return this.refreshResult;
  }
}

describe('authInterceptor', () => {
  let http: HttpClient;
  let backend: HttpTestingController;
  let store: FakeStore;

  beforeEach(() => {
    store = new FakeStore();
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([authInterceptor])),
        provideHttpClientTesting(),
        { provide: AuthStore, useValue: store },
      ],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  it('adds the Bearer token to API calls', () => {
    http.get('/api/v1/jobs').subscribe();
    expect(backend.expectOne('/api/v1/jobs').request.headers.get('Authorization')).toBe(
      'Bearer old-token',
    );
  });

  it('never adds it to public auth endpoints or to non-API URLs', () => {
    http.post('/api/v1/auth/login', {}).subscribe();
    http.post('/api/v1/auth/password-reset/confirm', {}).subscribe();
    http.get('/assets/logo.svg').subscribe();
    expect(backend.expectOne('/api/v1/auth/login').request.headers.has('Authorization')).toBe(
      false,
    );
    expect(
      backend.expectOne('/api/v1/auth/password-reset/confirm').request.headers.has('Authorization'),
    ).toBe(false);
    expect(backend.expectOne('/assets/logo.svg').request.headers.has('Authorization')).toBe(false);
  });

  it('but does add it to /auth/me', () => {
    http.get('/api/v1/auth/me').subscribe();
    expect(backend.expectOne('/api/v1/auth/me').request.headers.get('Authorization')).toBe(
      'Bearer old-token',
    );
  });

  it('on 401 refreshes once and retries the request with the new token', () => {
    let body: unknown;
    http.get('/api/v1/jobs').subscribe((b) => (body = b));
    backend
      .expectOne('/api/v1/jobs')
      .flush({ code: 'UNAUTHORIZED' }, { status: 401, statusText: 'Unauthorized' });

    store.refreshResult.next('new-token');
    store.refreshResult.complete();

    const retry = backend.expectOne('/api/v1/jobs');
    expect(retry.request.headers.get('Authorization')).toBe('Bearer new-token');
    retry.flush({ content: [] });
    expect(body).toEqual({ content: [] });
    expect(store.refreshCalls).toBe(1);
  });

  it('a 401 on the retry is final: no second refresh, no loop', () => {
    let failed = 0;
    http.get('/api/v1/jobs').subscribe({ error: () => failed++ });
    backend.expectOne('/api/v1/jobs').flush({}, { status: 401, statusText: 'Unauthorized' });
    store.refreshResult.next('new-token');
    backend.expectOne('/api/v1/jobs').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(failed).toBe(1);
    expect(store.refreshCalls).toBe(1);
  });

  it('when the refresh fails, the session is over and the original 401 reaches the caller', () => {
    let status = 0;
    store.refresh = () => {
      store.refreshCalls++;
      return throwError(() => new Error('refresh 401')) as unknown as Subject<string>;
    };
    http.get('/api/v1/jobs').subscribe({ error: (e) => (status = e.status) });
    backend.expectOne('/api/v1/jobs').flush({}, { status: 401, statusText: 'Unauthorized' });
    expect(store.sessionExpired).toHaveBeenCalledOnce();
    expect(status).toBe(401);
  });

  it('leaves other errors (403, 500) alone', () => {
    let status = 0;
    http.get('/api/v1/users').subscribe({ error: (e) => (status = e.status) });
    backend.expectOne('/api/v1/users').flush({}, { status: 403, statusText: 'Forbidden' });
    expect(status).toBe(403);
    expect(store.refreshCalls).toBe(0);
  });
});
