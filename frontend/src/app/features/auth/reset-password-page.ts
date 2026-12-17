import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import {
  AbstractControl,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RouterLink } from '@angular/router';

import { Api } from '../../api/api';
import { confirmPasswordReset } from '../../api/fn/auth/confirm-password-reset';
import { errorMessage } from '../../core/http/api-error';
import { AuthCard } from '../../shared/auth-card';

function passwordsMatch(group: AbstractControl): ValidationErrors | null {
  return group.get('newPassword')?.value === group.get('confirmPassword')?.value
    ? null
    : { mismatch: true };
}

/** Where the emailed reset link lands: /reset-password?token=... (see AccountEmailListener.RESET_PATH). */
@Component({
  selector: 'app-reset-password-page',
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
    <app-auth-card heading="Choose a new password">
      @if (done()) {
        <p role="status">
          Your password was changed and you were signed out everywhere. Log in with the new
          password.
        </p>
        <a mat-flat-button routerLink="/login">Log in</a>
      } @else if (!token()) {
        <p class="form-error" role="alert">
          This link is incomplete. Copy the whole link from the email.
        </p>
        <a mat-button routerLink="/forgot-password">Request a new link</a>
      } @else {
        <form [formGroup]="form" (ngSubmit)="submit()" class="form-stack" novalidate>
          <mat-form-field>
            <mat-label>New password</mat-label>
            <input
              matInput
              type="password"
              formControlName="newPassword"
              autocomplete="new-password"
            />
            <mat-hint>8 to 72 characters</mat-hint>
          </mat-form-field>
          <mat-form-field>
            <mat-label>Repeat new password</mat-label>
            <input
              matInput
              type="password"
              formControlName="confirmPassword"
              autocomplete="new-password"
            />
          </mat-form-field>
          @if (form.hasError('mismatch') && form.controls.confirmPassword.touched) {
            <p class="form-error" role="alert">The passwords don't match.</p>
          }
          @if (error()) {
            <p class="form-error" role="alert">{{ error() }}</p>
            <a mat-button routerLink="/forgot-password">Request a new link</a>
          }
          <button mat-flat-button type="submit" [disabled]="busy()">Change password</button>
        </form>
      }
    </app-auth-card>
  `,
})
export class ResetPasswordPage {
  private readonly api = inject(Api);

  readonly token = input<string>();
  readonly form = inject(NonNullableFormBuilder).group(
    {
      newPassword: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
      confirmPassword: ['', Validators.required],
    },
    { validators: passwordsMatch },
  );
  readonly busy = signal(false);
  readonly done = signal(false);
  readonly error = signal<string | null>(null);

  async submit(): Promise<void> {
    const token = this.token();
    if (this.form.invalid || !token) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    try {
      await this.api.invoke(confirmPasswordReset, {
        body: { token, newPassword: this.form.getRawValue().newPassword },
      });
      this.done.set(true);
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }
}
