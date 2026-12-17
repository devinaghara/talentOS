import { ChangeDetectionStrategy, Component, OnInit, inject, input, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { RouterLink } from '@angular/router';

import { Api } from '../../api/api';
import { verifyEmail } from '../../api/fn/auth/verify-email';
import { errorMessage } from '../../core/http/api-error';
import { AuthCard } from '../../shared/auth-card';

/** Where the emailed verification link lands: /verify-email?token=... (see AccountEmailListener.VERIFY_PATH). */
@Component({
  selector: 'app-verify-email-page',
  imports: [RouterLink, MatButtonModule, MatProgressBarModule, AuthCard],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-auth-card heading="Verify your email">
      @switch (state()) {
        @case ('working') {
          <mat-progress-bar mode="indeterminate" aria-label="Verifying" />
        }
        @case ('done') {
          <p role="status">Your email is verified. You can log in now.</p>
          <a mat-flat-button routerLink="/login">Log in</a>
        }
        @case ('failed') {
          <p class="form-error" role="alert">{{ error() }}</p>
          <p>Links work once and expire after 24 hours. Log in to request a new one.</p>
          <a mat-button routerLink="/login">Go to log in</a>
        }
      }
    </app-auth-card>
  `,
})
export class VerifyEmailPage implements OnInit {
  private readonly api = inject(Api);

  readonly token = input<string>();
  readonly state = signal<'working' | 'done' | 'failed'>('working');
  readonly error = signal<string | null>(null);

  async ngOnInit(): Promise<void> {
    const token = this.token();
    if (!token) {
      this.fail('This link is incomplete. Copy the whole link from the email.');
      return;
    }
    try {
      await this.api.invoke(verifyEmail, { body: { token } });
      this.state.set('done');
    } catch (e) {
      this.fail(errorMessage(e));
    }
  }

  private fail(message: string): void {
    this.error.set(message);
    this.state.set('failed');
  }
}
