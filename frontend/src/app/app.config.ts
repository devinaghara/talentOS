import { provideHttpClient, withFetch, withInterceptors } from '@angular/common/http';
import {
  ApplicationConfig,
  inject,
  provideAppInitializer,
  provideBrowserGlobalErrorListeners,
} from '@angular/core';
import { MatIconRegistry } from '@angular/material/icon';
import { provideRouter, withComponentInputBinding } from '@angular/router';

import { provideApiConfiguration } from './api/api-configuration';
import { routes } from './app.routes';
import { authInterceptor } from './core/auth/auth.interceptor';
import { AuthStore } from './core/auth/auth-store';

export const appConfig: ApplicationConfig = {
  providers: [
    provideBrowserGlobalErrorListeners(),
    // Route params, query params and route data become component inputs (e.g. ?token= on /verify-email).
    provideRouter(routes, withComponentInputBinding()),
    provideHttpClient(withFetch(), withInterceptors([authInterceptor])),
    // The generated client's paths already start with /api/v1: an empty root keeps every call same-origin,
    // which is what lets the browser send the SameSite=Strict refresh cookie (dev: proxy.conf.json → :8080).
    provideApiConfiguration(''),
    // Before the first navigation: turn a surviving refresh cookie back into a session, so a reload keeps you logged in.
    provideAppInitializer(() => inject(AuthStore).restoreSession()),
    provideAppInitializer(() => {
      inject(MatIconRegistry).setDefaultFontSetClass('material-symbols-outlined');
    }),
  ],
};
