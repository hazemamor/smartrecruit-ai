import { Component } from '@angular/core';

@Component({
  selector: 'app-auth-layout',
  standalone: true,
  template: `
    <div class="auth">
      <section class="auth-hero">
        <div class="brand">
          <span class="brand-mark">
            <svg width="20" height="20" viewBox="0 0 32 32" aria-hidden="true"><path d="M6 24h6V12H6zm8 0h6v-7h-6zm8 0h4V6h-4z" fill="#fff"/></svg>
          </span>
          SmartRecruit AI
        </div>
        <div>
          <h1>Chaque candidature mérite un suivi clair.</h1>
          <p>Offres, CV et entretiens réunis dans un seul espace. Vous gardez la main sur chaque décision.</p>
          <div class="hero-pipe" aria-hidden="true">
            <div class="line"><span>Reçues</span><div class="bar"><i style="width:100%"></i></div></div>
            <div class="line"><span>En revue</span><div class="bar"><i style="width:72%"></i></div></div>
            <div class="line"><span>Présélection</span><div class="bar"><i style="width:44%"></i></div></div>
            <div class="line"><span>Entretien</span><div class="bar"><i style="width:26%"></i></div></div>
          </div>
        </div>
        <small>Projet de fin d'études · ESPRIT</small>
      </section>
      <section class="auth-panel"><div class="auth-card"><ng-content /></div></section>
    </div>`
})
export class AuthLayoutComponent {}
