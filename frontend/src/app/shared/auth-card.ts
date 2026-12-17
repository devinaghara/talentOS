import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatCardModule } from '@angular/material/card';

/** The centred card every signed-out page (login, sign-up, email links) sits in. */
@Component({
  selector: 'app-auth-card',
  imports: [MatCardModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="auth-page">
      <p class="brand">TalentOS</p>
      <mat-card appearance="outlined" class="auth-card">
        <mat-card-header>
          <mat-card-title
            ><h1>{{ heading() }}</h1></mat-card-title
          >
        </mat-card-header>
        <mat-card-content>
          <ng-content />
        </mat-card-content>
      </mat-card>
    </main>
  `,
  styles: `
    .auth-page {
      min-height: 100vh;
      display: flex;
      flex-direction: column;
      align-items: center;
      justify-content: center;
      padding: 24px;
      box-sizing: border-box;
    }
    .brand {
      font: var(--mat-sys-headline-small);
      color: var(--mat-sys-primary);
      margin: 0 0 16px;
    }
    .auth-card {
      width: 100%;
      max-width: 420px;
    }
    h1 {
      font: var(--mat-sys-title-large);
      margin: 0 0 8px;
    }
  `,
})
export class AuthCard {
  readonly heading = input.required<string>();
}
