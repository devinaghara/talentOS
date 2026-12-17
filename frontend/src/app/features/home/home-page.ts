import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { MatCardModule } from '@angular/material/card';
import { MatChipsModule } from '@angular/material/chips';

import { AuthStore } from '../../core/auth/auth-store';
import { formatRole } from '../../layout/shell';

@Component({
  selector: 'app-home-page',
  imports: [MatCardModule, MatChipsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1 class="page-title">Welcome, {{ store.user()?.firstName }}</h1>
    <mat-card appearance="outlined" class="summary">
      <mat-card-content>
        <dl>
          <dt>Organization</dt>
          <dd>{{ store.user()?.organization?.name }} ({{ store.user()?.organization?.slug }})</dd>
          <dt>Your role</dt>
          <dd>{{ role() }}</dd>
          <dt>You can</dt>
          <dd>
            <mat-chip-set aria-label="Your permissions">
              @for (permission of permissions(); track permission) {
                <mat-chip>{{ permission }}</mat-chip>
              }
            </mat-chip-set>
          </dd>
        </dl>
      </mat-card-content>
    </mat-card>
  `,
  styles: `
    .summary {
      max-width: 720px;
    }
    dl {
      display: grid;
      grid-template-columns: max-content 1fr;
      gap: 12px 24px;
      margin: 0;
      align-items: center;
    }
    dt {
      color: var(--mat-sys-on-surface-variant);
    }
    dd {
      margin: 0;
    }
  `,
})
export class HomePage {
  protected readonly store = inject(AuthStore);
  protected readonly role = computed(() => formatRole(this.store.user()?.role));
  protected readonly permissions = computed(() => [...this.store.permissions()].sort());
}
