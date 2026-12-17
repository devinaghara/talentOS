import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RouterLink } from '@angular/router';

import { Api } from '../../api/api';
import { requestPasswordReset } from '../../api/fn/auth/request-password-reset';
import { errorMessage } from '../../core/http/api-error';
import { AuthCard } from '../../shared/auth-card';

@Component({
  selector: 'app-forgot-password-page',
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
    <app-auth-card heading="Reset your password">
      @if (sent()) {
        <!-- Same text whether or not the account exists: the API answers 202 for everyone on purpose. -->
        <p role="status">
          If an account exists for that address, we've emailed a reset link. It's valid for 30
          minutes.
        </p>
      } @else {
        <form [formGroup]="form" (ngSubmit)="submit()" class="form-stack" novalidate>
          <p>Enter your email and we'll send you a link to choose a new password.</p>
          <mat-form-field>
            <mat-label>Email</mat-label>
            <input matInput type="email" formControlName="email" autocomplete="email" />
          </mat-form-field>
          @if (error()) {
            <p class="form-error" role="alert">{{ error() }}</p>
          }
          <button mat-flat-button type="submit" [disabled]="busy()">Send reset link</button>
        </form>
      }
      <p class="form-links"><a routerLink="/login">Back to log in</a></p>
    </app-auth-card>
  `,
})
export class ForgotPasswordPage {
  private readonly api = inject(Api);

  readonly form = inject(NonNullableFormBuilder).group({
    email: ['', [Validators.required, Validators.email]],
  });
  readonly busy = signal(false);
  readonly sent = signal(false);
  readonly error = signal<string | null>(null);

  async submit(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.api.invoke(requestPasswordReset, { body: this.form.getRawValue() });
      this.sent.set(true);
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }
}
