import { TestBed } from '@angular/core/testing';
import {
  ActivatedRouteSnapshot,
  Router,
  RouterStateSnapshot,
  UrlTree,
  provideRouter,
} from '@angular/router';

import { AuthStore } from './auth-store';
import { authGuard, guestGuard, permissionGuard } from './guards';
import { Permission } from './permissions';

describe('route guards', () => {
  let signedIn = false;
  let granted = new Set<Permission>();

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([]),
        {
          provide: AuthStore,
          useValue: {
            isAuthenticated: () => signedIn,
            hasPermission: (p: Permission) => granted.has(p),
          },
        },
      ],
    });
  });

  const run = (guard: typeof authGuard, url = '/jobs?page=2') =>
    TestBed.runInInjectionContext(() =>
      guard({} as ActivatedRouteSnapshot, { url } as RouterStateSnapshot),
    );
  const path = (result: unknown) => TestBed.inject(Router).serializeUrl(result as UrlTree);

  it('authGuard sends signed-out users to /login and remembers where they were going', () => {
    signedIn = false;
    expect(path(run(authGuard))).toBe('/login?returnUrl=%2Fjobs%3Fpage%3D2');
    signedIn = true;
    expect(run(authGuard)).toBe(true);
  });

  it('guestGuard sends signed-in users home', () => {
    signedIn = true;
    expect(path(run(guestGuard))).toBe('/');
    signedIn = false;
    expect(run(guestGuard)).toBe(true);
  });

  it('permissionGuard lets through only users with the permission', () => {
    granted = new Set(['JOB_VIEW']);
    expect(run(permissionGuard('JOB_VIEW'))).toBe(true);
    expect(path(run(permissionGuard('USER_MANAGE')))).toBe('/forbidden');
  });
});
