import { Routes } from '@angular/router';

import { authGuard, guestGuard } from './core/auth/guards';
import { MessagePage } from './features/message-page';

export const routes: Routes = [
  // Signed out. The two email-link pages are open to everyone: a link may be opened while logged in.
  {
    path: 'login',
    canActivate: [guestGuard],
    title: 'Log in · TalentOS',
    loadComponent: () => import('./features/auth/login-page').then((m) => m.LoginPage),
  },
  {
    path: 'register',
    canActivate: [guestGuard],
    title: 'Create your organization · TalentOS',
    loadComponent: () => import('./features/auth/register-page').then((m) => m.RegisterPage),
  },
  {
    path: 'forgot-password',
    canActivate: [guestGuard],
    title: 'Reset password · TalentOS',
    loadComponent: () =>
      import('./features/auth/forgot-password-page').then((m) => m.ForgotPasswordPage),
  },
  {
    path: 'verify-email',
    title: 'Verify email · TalentOS',
    loadComponent: () => import('./features/auth/verify-email-page').then((m) => m.VerifyEmailPage),
  },
  {
    path: 'reset-password',
    title: 'Choose a new password · TalentOS',
    loadComponent: () =>
      import('./features/auth/reset-password-page').then((m) => m.ResetPasswordPage),
  },

  // Signed in: everything inside the shell.
  {
    path: '',
    canActivate: [authGuard],
    loadComponent: () => import('./layout/shell').then((m) => m.Shell),
    children: [
      {
        path: '',
        pathMatch: 'full',
        title: 'Home · TalentOS',
        loadComponent: () => import('./features/home/home-page').then((m) => m.HomePage),
      },
      {
        path: 'forbidden',
        component: MessagePage,
        title: 'No access · TalentOS',
        data: {
          heading: 'No access',
          text: "Your role doesn't include this page. Ask an organization admin if you need it.",
        },
      },
      {
        path: '**',
        component: MessagePage,
        title: 'Not found · TalentOS',
        data: { heading: 'Page not found', text: "This page doesn't exist." },
      },
    ],
  },
];
