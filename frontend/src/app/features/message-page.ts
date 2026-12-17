import { ChangeDetectionStrategy, Component, input } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { RouterLink } from '@angular/router';

/** Small full-page message for 403/404 routes; heading and text come from the route's data. */
@Component({
  selector: 'app-message-page',
  imports: [RouterLink, MatButtonModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <section class="message">
      <h1 class="page-title">{{ heading() }}</h1>
      <p>{{ text() }}</p>
      <a mat-button routerLink="/">Go home</a>
    </section>
  `,
  styles: `
    .message {
      padding: 48px 24px;
      text-align: center;
    }
  `,
})
export class MessagePage {
  readonly heading = input('');
  readonly text = input('');
}
