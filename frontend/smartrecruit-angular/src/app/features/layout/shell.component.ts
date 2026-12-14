import { Component, computed, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { filter } from 'rxjs';
import { ROLE_LABEL } from '../../core/labels';
import { AuthService } from '../../core/services/auth.service';

interface NavItem { path: string; label: string; icon: string; }

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, MatIconModule, MatButtonModule, MatTooltipModule],
  template: `
    <div class="shell">
      <aside class="side" [class.open]="open()">
        <div class="brand">
          <span class="brand-mark">
            <svg width="20" height="20" viewBox="0 0 32 32" aria-hidden="true"><path d="M6 24h6V12H6zm8 0h6v-7h-6zm8 0h4V6h-4z" fill="#fff"/></svg>
          </span>
          SmartRecruit
        </div>
        <nav class="nav" aria-label="Navigation principale">
          @for (item of nav(); track item.path) {
            <a [routerLink]="item.path" routerLinkActive="active"><mat-icon>{{ item.icon }}</mat-icon>{{ item.label }}</a>
          }
        </nav>
        <div class="me">
          <span class="avatar">{{ initials() }}</span>
          <div><b>{{ auth.user()?.fullName }}</b><small>{{ roleLabel() }}</small></div>
          <button mat-icon-button (click)="auth.logout()" matTooltip="Se déconnecter" aria-label="Se déconnecter"><mat-icon>logout</mat-icon></button>
        </div>
      </aside>
      <div class="scrim" [class.open]="open()" (click)="open.set(false)"></div>
      <div class="main">
        <div class="topbar">
          <button mat-icon-button (click)="open.set(true)" aria-label="Ouvrir le menu"><mat-icon>menu</mat-icon></button>
          <strong class="brand" style="font-size:17px">SmartRecruit</strong>
        </div>
        <router-outlet />
      </div>
    </div>`
})
export class ShellComponent {
  auth = inject(AuthService);
  open = signal(false);

  constructor() {
    inject(Router).events.pipe(filter(e => e instanceof NavigationEnd)).subscribe(() => this.open.set(false));
  }

  roleLabel = computed(() => (this.auth.role() ? ROLE_LABEL[this.auth.role()!] : ''));
  initials = computed(() =>
    (this.auth.user()?.fullName ?? '?').split(' ').filter(Boolean).slice(0, 2).map(p => p[0].toUpperCase()).join(''));

  nav = computed<NavItem[]>(() => {
    const role = this.auth.role();
    const items: NavItem[] = [
      { path: '/dashboard', label: 'Tableau de bord', icon: 'space_dashboard' },
      { path: '/jobs', label: role === 'CANDIDATE' ? 'Offres d\'emploi' : 'Offres', icon: 'work_outline' },
      { path: '/applications', label: role === 'CANDIDATE' ? 'Mes candidatures' : 'Candidatures', icon: 'assignment_ind' }
    ];
    if (role === 'CANDIDATE') items.push({ path: '/resumes', label: 'Mes CV', icon: 'description' });
    items.push({ path: '/interviews', label: 'Entretiens', icon: 'event' });
    if (role === 'ADMIN' || role === 'RECRUITER') {
      items.push({ path: '/assistant', label: 'Assistant IA', icon: 'smart_toy' });
      items.push({ path: '/matching', label: 'Matching CV', icon: 'query_stats' });
      items.push({ path: '/documents', label: 'Documents RH', icon: 'library_books' });
    }
    if (role === 'ADMIN') items.push({ path: '/users', label: 'Utilisateurs', icon: 'group' });
    return items;
  });
}
