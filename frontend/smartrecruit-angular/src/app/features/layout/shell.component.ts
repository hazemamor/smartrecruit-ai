import { Component, computed, inject, signal } from '@angular/core';
import { NavigationEnd, Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatTooltipModule } from '@angular/material/tooltip';
import { filter } from 'rxjs';
import { ROLE_LABEL } from '../../core/labels';
import { AuthService } from '../../core/services/auth.service';

interface NavItem { path: string; label: string; icon: string; }
interface NavGroup { label: string; items: NavItem[]; }

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive, MatIconModule, MatButtonModule, MatTooltipModule],
  template: `
    <div class="shell">
      <aside class="side" [class.open]="open()">
        <div class="brand">
          <span class="brand-mark"><svg width="26" height="26" viewBox="0 0 38 38" fill="none" aria-hidden="true"><path d="M8 24.5C9.8 29 13.6 32 19 32c5.9 0 10-3.4 10-8.1 0-4.2-2.5-6.5-8.7-8-3.9-1-5.3-1.8-5.3-3.7 0-1.7 1.6-2.9 4.2-2.9 3 0 5.2 1.3 6.7 3.8" stroke="#fff" stroke-width="3.1" stroke-linecap="round"/><path d="M10 9v5M7.5 11.5h5" stroke="#a6f2e9" stroke-width="2" stroke-linecap="round"/><circle cx="29.2" cy="8.8" r="2" fill="#a6f2e9"/></svg></span>
          <span class="brand-copy"><strong>Smart<span>Recruit</span></strong><small>Talent intelligence</small></span>
        </div>
        <div class="workspace">
          <span class="logo">{{ auth.isStaff() ? 'R' : 'C' }}</span>
          <div><span>{{ auth.isStaff() ? 'ESPACE DE TRAVAIL' : 'MON ESPACE' }}</span><strong>{{ auth.isStaff() ? 'Recrutement' : 'Candidat' }}</strong></div>
        </div>
        @for (g of groups(); track g.label) {
          <p class="nav-label">{{ g.label }}</p>
          <nav class="nav" [attr.aria-label]="g.label">
            @for (item of g.items; track item.path) {
              <a [routerLink]="item.path" routerLinkActive="active"><span class="nav-icon"><mat-icon>{{ item.icon }}</mat-icon></span>{{ item.label }}</a>
            }
          </nav>
        }
        <div class="me">
          <span class="avatar">{{ initials() }}<i></i></span>
          <div><b>{{ auth.user()?.fullName }}</b><small>{{ roleLabel() }}</small></div>
          <button mat-icon-button (click)="auth.logout()" matTooltip="Se déconnecter" aria-label="Se déconnecter"><mat-icon>logout</mat-icon></button>
        </div>
      </aside>
      <div class="scrim" [class.open]="open()" (click)="open.set(false)"></div>
      <div class="main">
        <div class="topbar">
          <button mat-icon-button (click)="open.set(true)" aria-label="Ouvrir le menu"><mat-icon>menu</mat-icon></button>
          <strong class="brand-copy"><strong>Smart<span>Recruit</span></strong></strong>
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

  groups = computed<NavGroup[]>(() => {
    const role = this.auth.role();
    if (role === 'CANDIDATE') {
      return [{ label: 'MON ESPACE', items: [
        { path: '/dashboard', label: 'Tableau de bord', icon: 'space_dashboard' },
        { path: '/jobs', label: 'Offres d\'emploi', icon: 'work_outline' },
        { path: '/applications', label: 'Mes candidatures', icon: 'assignment_ind' },
        { path: '/resumes', label: 'Mes CV', icon: 'description' },
        { path: '/interviews', label: 'Entretiens', icon: 'event' }
      ] }];
    }
    const groups: NavGroup[] = [
      { label: 'RECRUTEMENT', items: [
        { path: '/dashboard', label: 'Tableau de bord', icon: 'space_dashboard' },
        { path: '/jobs', label: 'Offres', icon: 'work_outline' },
        { path: '/applications', label: 'Candidatures', icon: 'assignment_ind' },
        { path: '/interviews', label: 'Entretiens', icon: 'event' },
        { path: '/analytics', label: 'Statistiques', icon: 'insights' }
      ] },
      { label: 'OUTILS INTELLIGENTS', items: [
        { path: '/assistant', label: 'Assistant IA', icon: 'smart_toy' },
        { path: '/matching', label: 'Matching CV', icon: 'query_stats' },
        { path: '/documents', label: 'Documents RH', icon: 'library_books' }
      ] }
    ];
    if (role === 'ADMIN') groups.push({ label: 'ADMINISTRATION', items: [{ path: '/users', label: 'Utilisateurs', icon: 'group' }] });
    return groups;
  });
}
