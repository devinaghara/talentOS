import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { Router, RouterLink } from '@angular/router';

import { Api } from '../../api/api';
import { resendVerification } from '../../api/fn/auth/resend-verification';
import { AuthStore } from '../../core/auth/auth-store';
import { apiError, errorMessage } from '../../core/http/api-error';
import { AuthCard } from '../../shared/auth-card';

@Component({
  selector: 'app-login-page',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    AuthCard,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-auth-card heading="Log in">
      <form [formGroup]="form" (ngSubmit)="submit()" class="form-stack" novalidate>
        <mat-form-field>
          <mat-label>Email</mat-label>
          <input matInput type="email" formControlName="email" autocomplete="username" />
        </mat-form-field>
        <mat-form-field>
          <mat-label>Password</mat-label>
          <input
            matInput
            type="password"
            formControlName="password"
            autocomplete="current-password"
          />
        </mat-form-field>

        @if (error()) {
          <p class="form-error" role="alert">{{ error() }}</p>
        }
        @if (notVerified()) {
          <p class="form-note">
            Your email address isn't verified yet. Open the link we emailed you, or
            <button mat-button type="button" (click)="resend()" [disabled]="busy()">
              send a new link
            </button>
          </p>
        }
        @if (resent()) {
          <p class="form-note" role="status">
            If that address needs verifying, a new link is on its way.
          </p>
        }

        <button mat-flat-button type="submit" [disabled]="busy()">Log in</button>
      </form>
      <p class="form-links">
        <a routerLink="/forgot-password">Forgot password?</a>
        <a routerLink="/register">Create an organization</a>
      </p>
    </app-auth-card>
  `,
})
export class LoginPage {
  private readonly store = inject(AuthStore);
  private readonly api = inject(Api);
  private readonly router = inject(Router);

  /** Bound from ?returnUrl= (withComponentInputBinding): where the guard or an expired session sent us from. */
  readonly returnUrl = input<string>();

  readonly form = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
    password: ['', Validators.required],
  });
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly notVerified = signal(false);
  readonly resent = signal(false);

  async submit(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.notVerified.set(false);
    this.resent.set(false);
    try {
      const { email, password } = this.form.getRawValue();
      await this.store.login(email, password);
      await this.router.navigateByUrl(this.safeReturnUrl());
    } catch (e) {
      if (apiError(e)?.code === 'EMAIL_NOT_VERIFIED') {
        this.notVerified.set(true);
      } else {
        this.error.set(errorMessage(e));
      }
    } finally {
      this.busy.set(false);
    }
  }

  async resend(): Promise<void> {
    this.busy.set(true);
    try {
      await this.api.invoke(resendVerification, { body: { email: this.form.getRawValue().email } });
      this.notVerified.set(false);
      this.resent.set(true);
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }

  /** Only in-app paths: a crafted ?returnUrl=https://evil.example must not turn login into an open redirect. */
  private safeReturnUrl(): string {
    const url = this.returnUrl();
    return url && url.startsWith('/') && !url.startsWith('//') ? url : '/';
  }
}
