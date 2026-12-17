import { BreakpointObserver, Breakpoints } from '@angular/cdk/layout';
import { ChangeDetectionStrategy, Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { MatButtonModule } from '@angular/material/button';
import { MatDividerModule } from '@angular/material/divider';
import { MatIconModule } from '@angular/material/icon';
import { MatListModule } from '@angular/material/list';
import { MatMenuModule } from '@angular/material/menu';
import { MatSidenavModule } from '@angular/material/sidenav';
import { MatToolbarModule } from '@angular/material/toolbar';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { map } from 'rxjs';

import { AuthStore } from '../core/auth/auth-store';
import { Permission } from '../core/auth/permissions';

interface NavItem {
  label: string;
  icon: string;
  path: string;
  /** Hidden unless the user has it. Keep in sync with the route's permissionGuard. */
  permission?: Permission;
}

/** Menu entries; later slices add Users, Organization, Jobs, Candidates. */
const NAV: NavItem[] = [{ label: 'Home', icon: 'home', path: '/' }];

/** The signed-in frame: toolbar, side menu (filtered by /auth/me permissions) and the routed page. */
@Component({
  selector: 'app-shell',
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    MatToolbarModule,
    MatSidenavModule,
    MatListModule,
    MatIconModule,
    MatButtonModule,
    MatMenuModule,
    MatDividerModule,
  ],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <mat-toolbar class="toolbar">
      @if (handset()) {
        <button mat-icon-button (click)="drawer.toggle()" aria-label="Toggle menu">
          <mat-icon>menu</mat-icon>
        </button>
      }
      <span class="brand">TalentOS</span>
      <span class="org">{{ store.user()?.organization?.name }}</span>
      <span class="spacer"></span>
      <button mat-button [matMenuTriggerFor]="userMenu" aria-label="Account menu">
        <mat-icon>account_circle</mat-icon>
        {{ store.user()?.firstName }}
      </button>
      <mat-menu #userMenu="matMenu">
        <div class="menu-identity">
          <strong>{{ store.user()?.firstName }} {{ store.user()?.lastName }}</strong>
          <span>{{ store.user()?.email }}</span>
          <span>{{ roleLabel() }}</span>
        </div>
        <mat-divider />
        <button mat-menu-item (click)="store.logout()"><mat-icon>logout</mat-icon>Log out</button>
      </mat-menu>
    </mat-toolbar>

    <mat-sidenav-container class="container">
      <mat-sidenav
        #drawer
        [mode]="handset() ? 'over' : 'side'"
        [opened]="!handset()"
        class="sidenav"
      >
        <mat-nav-list>
          @for (item of nav(); track item.path) {
            <a
              mat-list-item
              [routerLink]="item.path"
              routerLinkActive
              #active="routerLinkActive"
              [routerLinkActiveOptions]="{ exact: item.path === '/' }"
              [activated]="active.isActive"
              (click)="handset() && drawer.close()"
            >
              <mat-icon matListItemIcon>{{ item.icon }}</mat-icon>
              <span matListItemTitle>{{ item.label }}</span>
            </a>
          }
        </mat-nav-list>
      </mat-sidenav>
      <mat-sidenav-content class="content">
        <router-outlet />
      </mat-sidenav-content>
    </mat-sidenav-container>
  `,
  styles: `
    :host {
      display: flex;
      flex-direction: column;
      height: 100vh;
    }
    .toolbar {
      gap: 12px;
      border-bottom: 1px solid var(--mat-sys-outline-variant);
    }
    .brand {
      color: var(--mat-sys-primary);
    }
    .org {
      font: var(--mat-sys-body-large);
      color: var(--mat-sys-on-surface-variant);
    }
    .spacer {
      flex: 1;
    }
    .container {
      flex: 1;
    }
    .sidenav {
      width: 232px;
      border-right: 1px solid var(--mat-sys-outline-variant);
    }
    .content {
      padding: 24px;
      box-sizing: border-box;
    }
    .menu-identity {
      display: flex;
      flex-direction: column;
      padding: 12px 16px;
      gap: 2px;
      font: var(--mat-sys-body-small);
      color: var(--mat-sys-on-surface-variant);
    }
    .menu-identity strong {
      font: var(--mat-sys-body-large);
      color: var(--mat-sys-on-surface);
    }
  `,
})
export class Shell {
  protected readonly store = inject(AuthStore);

  protected readonly handset = toSignal(
    inject(BreakpointObserver)
      .observe(Breakpoints.Handset)
      .pipe(map((result) => result.matches)),
    { initialValue: false },
  );
  protected readonly nav = computed(() =>
    NAV.filter((item) => !item.permission || this.store.permissions().has(item.permission)),
  );
  protected readonly roleLabel = computed(() => formatRole(this.store.user()?.role));
}

export function formatRole(role: string | undefined): string {
  return (role ?? '')
    .toLowerCase()
    .split('_')
    .map((w) => w.charAt(0).toUpperCase() + w.slice(1))
    .join(' ');
}
