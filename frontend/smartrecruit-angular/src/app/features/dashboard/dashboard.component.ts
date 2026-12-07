import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { APPLICATION_LABEL } from '../../core/labels';
import { Dashboard } from '../../core/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink, MatButtonModule, MatIconModule, MatProgressSpinnerModule],
  template: `
    <div class="page">
      <header class="page-head">
        <div>
          <h1>Bonjour {{ firstName() }}</h1>
          <p>{{ intro() }}</p>
        </div>
        @if (auth.isStaff()) {
          <a mat-flat-button color="primary" routerLink="/jobs/new"><mat-icon>add</mat-icon>Nouvelle offre</a>
        } @else {
          <a mat-flat-button color="primary" routerLink="/jobs"><mat-icon>search</mat-icon>Parcourir les offres</a>
        }
      </header>

      @if (data(); as d) {
        <section class="panel panel-pad" aria-labelledby="funnel-title">
          <div class="row-between" style="margin-bottom:18px">
            <h2 id="funnel-title" style="font-size:21px">Parcours des candidatures</h2>
            <span class="muted">{{ d.totalApplications }} au total</span>
          </div>
          <div class="funnel">
            @for (row of rows(); track row.key) {
              <div class="funnel-row">
                <span>{{ row.label }}</span>
                <div class="bar"><i [style.width.%]="row.pct"></i></div>
                <span class="num">{{ row.value }}</span>
              </div>
            }
          </div>
        </section>

        <div class="stats">
          <div class="panel stat"><span class="ico"><mat-icon>work_outline</mat-icon></span><div><strong>{{ d.activeJobs }}</strong><span>{{ auth.role() === 'CANDIDATE' ? 'Offres ouvertes' : 'Offres publiées' }}</span></div></div>
          <div class="panel stat"><span class="ico"><mat-icon>event</mat-icon></span><div><strong>{{ d.upcomingInterviews }}</strong><span>Entretiens à venir</span></div></div>
          <div class="panel stat"><span class="ico"><mat-icon>description</mat-icon></span><div><strong>{{ d.resumes }}</strong><span>{{ auth.role() === 'CANDIDATE' ? 'Mes CV' : 'CV reçus' }}</span></div></div>
          @if (d.usersCount !== undefined && d.usersCount !== null) {
            <div class="panel stat"><span class="ico"><mat-icon>group</mat-icon></span><div><strong>{{ d.usersCount }}</strong><span>Comptes</span></div></div>
          }
        </div>
      } @else if (loading()) {
        <div class="loading"><mat-spinner diameter="36" /></div>
      }
    </div>`
})
export class DashboardComponent implements OnInit {
  auth = inject(AuthService);
  private api = inject(ApiService);

  data = signal<Dashboard | null>(null);
  loading = signal(true);

  firstName = computed(() => this.auth.user()?.fullName.split(' ')[0] ?? '');
  intro = computed(() => {
    switch (this.auth.role()) {
      case 'CANDIDATE': return 'Voici où en sont vos candidatures.';
      case 'RECRUITER': return 'Voici l\'activité de vos offres.';
      default: return 'Voici l\'activité de toute la plateforme.';
    }
  });

  rows = computed(() => {
    const by = this.data()?.applicationsByStatus ?? {};
    const max = Math.max(1, ...Object.values(by));
    return Object.entries(by).map(([key, value]) => ({
      key, value, label: APPLICATION_LABEL[key as keyof typeof APPLICATION_LABEL] ?? key, pct: (value / max) * 100
    }));
  });

  ngOnInit(): void {
    this.api.dashboard().subscribe({
      next: d => { this.data.set(d); this.loading.set(false); },
      error: () => this.loading.set(false)
    });
  }
}
