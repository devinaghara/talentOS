import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { AuthStore } from './auth-store';
import { Permission } from './permissions';

/** Logged in, or off to /login (and back here afterwards). */
export const authGuard: CanActivateFn = (_route, state) => {
  const store = inject(AuthStore);
  const router = inject(Router);
  return (
    store.isAuthenticated() ||
    router.createUrlTree(['/login'], { queryParams: { returnUrl: state.url } })
  );
};

/** Login/sign-up pages make no sense when already logged in. */
export const guestGuard: CanActivateFn = () => {
  const store = inject(AuthStore);
  const router = inject(Router);
  return !store.isAuthenticated() || router.createUrlTree(['/']);
};

/** UX only: hides pages the user can't use. The API still refuses the calls (403) if someone gets there anyway. */
export function permissionGuard(permission: Permission): CanActivateFn {
  return () => {
    const store = inject(AuthStore);
    const router = inject(Router);
    return store.hasPermission(permission) || router.createUrlTree(['/forbidden']);
  };
}
