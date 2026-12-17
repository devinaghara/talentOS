import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';

import { Api } from '../../api/api';
import { AuthStore } from '../../core/auth/auth-store';
import { LoginPage } from './login-page';

function rejectWith(init: ConstructorParameters<typeof HttpErrorResponse>[0]) {
  return Promise.reject(new HttpErrorResponse(init));
}

describe('LoginPage', () => {
  // A plain stub, not vi.fn(): Vitest's mock tracks returned promises and reports a rejected one as a failure
  // even though the page handles it.
  let loginCalls: [string, string][] = [];
  let loginResult: () => Promise<void> = () => Promise.resolve();
  const login = (email: string, password: string) => {
    loginCalls.push([email, password]);
    return loginResult();
  };
  let navigate: ReturnType<typeof vi.fn>;

  function create(returnUrl?: string) {
    TestBed.configureTestingModule({
      imports: [LoginPage],
      providers: [
        provideRouter([]),
        { provide: AuthStore, useValue: { login } },
        { provide: Api, useValue: { invoke: vi.fn() } },
      ],
    });
    navigate = vi
      .spyOn(TestBed.inject(Router), 'navigateByUrl')
      .mockResolvedValue(true) as unknown as ReturnType<typeof vi.fn>;
    const fixture = TestBed.createComponent(LoginPage);
    if (returnUrl !== undefined) fixture.componentRef.setInput('returnUrl', returnUrl);
    fixture.componentInstance.form.setValue({ email: 'asha@acme.com', password: 'secret-pass' });
    return fixture;
  }

  beforeEach(() => {
    loginCalls = [];
    loginResult = () => Promise.resolve();
  });

  it('goes back to the page the user came from', async () => {
    await create('/jobs/42').componentInstance.submit();
    expect(loginCalls).toEqual([['asha@acme.com', 'secret-pass']]);
    expect(navigate).toHaveBeenCalledWith('/jobs/42');
  });

  it.each(['https://evil.example', '//evil.example/x', 'javascript:alert(1)'])(
    'ignores an outside returnUrl (%s)',
    async (url) => {
      await create(url).componentInstance.submit();
      expect(navigate).toHaveBeenCalledWith('/');
    },
  );

  it('offers a new verification link when the email is not verified yet', async () => {
    loginResult = () =>
      rejectWith({ status: 403, error: { code: 'EMAIL_NOT_VERIFIED', message: 'Verify first' } });
    const fixture = create();
    await fixture.componentInstance.submit();
    await fixture.whenStable();
    expect(fixture.componentInstance.notVerified()).toBe(true);
    expect(fixture.nativeElement.textContent).toContain('send a new link');
  });

  it('shows the server message on a wrong password', async () => {
    loginResult = () =>
      rejectWith({
        status: 401,
        error: { code: 'UNAUTHORIZED', message: 'Invalid email or password' },
      });
    const fixture = create();
    await fixture.componentInstance.submit();
    expect(fixture.componentInstance.error()).toBe('Invalid email or password');
  });
});
