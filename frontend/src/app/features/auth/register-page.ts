import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { RouterLink } from '@angular/router';

import { Api } from '../../api/api';
import { register } from '../../api/fn/auth/register';
import { resendVerification } from '../../api/fn/auth/resend-verification';
import { errorMessage, fieldErrors } from '../../core/http/api-error';
import { AuthCard } from '../../shared/auth-card';

@Component({
  selector: 'app-register-page',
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
    @if (sentTo(); as email) {
      <app-auth-card heading="Check your inbox">
        <p>
          We sent a verification link to <strong>{{ email }}</strong>. Open it to activate your
          account, then log in.
        </p>
        @if (resent()) {
          <p class="form-note" role="status">A new link is on its way.</p>
        }
        <p class="form-links">
          <button mat-button type="button" (click)="resend(email)" [disabled]="busy()">
            Send the link again
          </button>
          <a routerLink="/login">Back to log in</a>
        </p>
      </app-auth-card>
    } @else {
      <app-auth-card heading="Create your organization">
        <form [formGroup]="form" (ngSubmit)="submit()" class="form-stack" novalidate>
          <mat-form-field>
            <mat-label>Organization name</mat-label>
            <input matInput formControlName="organizationName" autocomplete="organization" />
            @if (serverErrors()['organizationName']; as message) {
              <mat-hint class="field-error">{{ message }}</mat-hint>
            }
          </mat-form-field>
          <div class="form-row">
            <mat-form-field>
              <mat-label>First name</mat-label>
              <input matInput formControlName="firstName" autocomplete="given-name" />
            </mat-form-field>
            <mat-form-field>
              <mat-label>Last name</mat-label>
              <input matInput formControlName="lastName" autocomplete="family-name" />
            </mat-form-field>
          </div>
          <mat-form-field>
            <mat-label>Work email</mat-label>
            <input matInput type="email" formControlName="email" autocomplete="email" />
            @if (serverErrors()['email']; as message) {
              <mat-hint class="field-error">{{ message }}</mat-hint>
            }
          </mat-form-field>
          <mat-form-field>
            <mat-label>Password</mat-label>
            <input
              matInput
              type="password"
              formControlName="password"
              autocomplete="new-password"
            />
            <mat-hint>8 to 72 characters</mat-hint>
          </mat-form-field>

          @if (error()) {
            <p class="form-error" role="alert">{{ error() }}</p>
          }
          <button mat-flat-button type="submit" [disabled]="busy()">Create organization</button>
        </form>
        <p class="form-links"><a routerLink="/login">Already have an account? Log in</a></p>
      </app-auth-card>
    }
  `,
})
export class RegisterPage {
  private readonly api = inject(Api);

  // Same limits as RegisterRequest on the server, so most mistakes are caught before a round trip.
  readonly form = inject(NonNullableFormBuilder).group({
    organizationName: ['', [Validators.required, Validators.maxLength(150)]],
    firstName: ['', [Validators.required, Validators.maxLength(100)]],
    lastName: ['', [Validators.required, Validators.maxLength(100)]],
    email: ['', [Validators.required, Validators.email, Validators.maxLength(254)]],
    password: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(72)]],
  });
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly serverErrors = signal<Record<string, string>>({});
  readonly sentTo = signal<string | null>(null);
  readonly resent = signal(false);

  async submit(): Promise<void> {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.error.set(null);
    this.serverErrors.set({});
    try {
      const response = await this.api.invoke(register, { body: this.form.getRawValue() });
      this.sentTo.set(response.email ?? this.form.getRawValue().email);
    } catch (e) {
      this.serverErrors.set(fieldErrors(e));
      this.error.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }

  async resend(email: string): Promise<void> {
    this.busy.set(true);
    try {
      await this.api.invoke(resendVerification, { body: { email } });
      this.resent.set(true);
    } catch (e) {
      this.error.set(errorMessage(e));
    } finally {
      this.busy.set(false);
    }
  }
}
