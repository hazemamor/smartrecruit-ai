import { Component } from '@angular/core';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'app-auth-layout',
  standalone: true,
  imports: [MatIconModule],
  template: `
    <div class="auth">
      <section class="auth-hero">
        <div class="hero-orb one"></div><div class="hero-orb two"></div>
        <div class="brand">
          <span class="brand-mark"><svg width="26" height="26" viewBox="0 0 38 38" fill="none" aria-hidden="true"><path d="M8 24.5C9.8 29 13.6 32 19 32c5.9 0 10-3.4 10-8.1 0-4.2-2.5-6.5-8.7-8-3.9-1-5.3-1.8-5.3-3.7 0-1.7 1.6-2.9 4.2-2.9 3 0 5.2 1.3 6.7 3.8" stroke="#fff" stroke-width="3.1" stroke-linecap="round"/><path d="M10 9v5M7.5 11.5h5" stroke="#a6f2e9" stroke-width="2" stroke-linecap="round"/><circle cx="29.2" cy="8.8" r="2" fill="#a6f2e9"/></svg></span>
          <span class="brand-copy"><strong>Smart<span>Recruit</span></strong><small>Talent intelligence</small></span>
        </div>
        <div class="auth-story">
          <span class="kicker"><i></i>RECRUTEZ AVEC CLARTÉ</span>
          <h1>Les meilleurs talents méritent les meilleures <em>décisions.</em></h1>
          <p>Offres, CV et entretiens réunis dans un seul espace. L'IA vous aide à analyser, vous gardez la main sur chaque décision.</p>
          <div class="talent-card" aria-hidden="true">
            <div class="head"><div><span>PARCOURS DE RECRUTEMENT</span><strong>Chaque étape reste visible</strong></div><span class="live"><i></i>Suivi</span></div>
            <div class="hero-pipe">
              <div class="line"><span>Reçues</span><div class="bar"><i style="width:100%"></i></div></div>
              <div class="line"><span>En revue</span><div class="bar"><i style="width:72%"></i></div></div>
              <div class="line"><span>Présélection</span><div class="bar"><i style="width:44%"></i></div></div>
              <div class="line"><span>Entretien</span><div class="bar"><i style="width:26%"></i></div></div>
            </div>
          </div>
        </div>
        <div class="trust">
          <span><mat-icon>verified_user</mat-icon>Décision toujours humaine</span>
          <span><mat-icon>lock</mat-icon>Accès selon votre rôle</span>
          <span><mat-icon>fact_check</mat-icon>Score explicable</span>
        </div>
      </section>
      <section class="auth-panel"><div class="auth-card"><ng-content /></div></section>
    </div>`
})
export class AuthLayoutComponent {}
