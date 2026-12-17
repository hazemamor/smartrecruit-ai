import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatButtonToggleModule } from '@angular/material/button-toggle';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { RouterLink } from '@angular/router';
import { APPLICATION_LABEL } from '../../core/labels';
import { Analytics, Kpi } from '../../core/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { errorMessage } from '../../core/util';
import { BarListComponent, ColumnChartComponent, DonutComponent, LineChartComponent } from '../../shared/charts.component';

const NOTIFICATION_LABEL: Record<string, string> = {
  APPLICATION_RECEIVED: 'Candidature reçue', APPLICATION_UNDER_REVIEW: 'En cours d\'examen', APPLICATION_SHORTLISTED: 'Présélection',
  APPLICATION_INTERVIEW: 'Entretien à venir', APPLICATION_ACCEPTED: 'Acceptation', APPLICATION_REJECTED: 'Refus',
  INTERVIEW_SCHEDULED: 'Entretien planifié', INTERVIEW_CANCELLED: 'Entretien annulé'
};

/**
 * Tableau de bord avancé : évolution des candidatures, entretiens et résultats du matching ML.
 * Toutes les valeurs viennent du serveur (périmètre du recruteur) ; aucune donnée simulée.
 */
@Component({
  selector: 'app-analytics',
  standalone: true,
  imports: [DatePipe, DecimalPipe, RouterLink, MatButtonModule, MatButtonToggleModule, MatIconModule, MatProgressSpinnerModule,
    BarListComponent, ColumnChartComponent, DonutComponent, LineChartComponent],
  template: `
    <div class="page">
      <header class="page-head">
        <div>
          <span class="eyebrow">STATISTIQUES</span>
          <h1>Tableau de bord avancé</h1>
          <p>Évolution des candidatures, entretiens et résultats du matching IA, calculés sur vos données réelles.</p>
        </div>
        <mat-button-toggle-group [value]="days()" (change)="setDays($event.value)" aria-label="Période analysée" hideSingleSelectionIndicator>
          @for (p of periods; track p.v) { <mat-button-toggle [value]="p.v">{{ p.l }}</mat-button-toggle> }
        </mat-button-toggle-group>
      </header>

      @if (loading() && !data()) {
        <div class="loading"><mat-spinner diameter="36" /></div>
      } @else if (error()) {
        <div class="panel panel-pad err">
          <mat-icon>cloud_off</mat-icon>
          <div><b>Impossible de charger les statistiques</b><p class="muted">{{ error() }}</p></div>
          <button mat-stroked-button (click)="load()">Réessayer</button>
        </div>
      } @else {
       @if (data(); as d) {
        <div class="kpis">
          <div class="panel kpi">
            <span class="k-label">Nouvelles candidatures</span>
            <strong>{{ d.kpis.newApplications.value }}</strong>
            <span class="delta" [class.up]="(d.kpis.newApplications.deltaPct ?? 0) > 0" [class.down]="(d.kpis.newApplications.deltaPct ?? 0) < 0">{{ deltaText(d.kpis.newApplications) }}</span>
          </div>
          <div class="panel kpi">
            <span class="k-label">Taux de progression</span>
            <strong>{{ d.kpis.progressRatePct == null ? '—' : (d.kpis.progressRatePct | number:'1.0-1') + ' %' }}</strong>
            <span class="k-hint">présélectionnées, en entretien ou acceptées</span>
          </div>
          <div class="panel kpi">
            <span class="k-label">Taux d'acceptation</span>
            <strong>{{ d.kpis.acceptanceRatePct == null ? '—' : (d.kpis.acceptanceRatePct | number:'1.0-1') + ' %' }}</strong>
            <span class="k-hint">candidatures acceptées</span>
          </div>
          <div class="panel kpi">
            <span class="k-label">Entretiens à venir</span>
            <strong>{{ d.kpis.interviewsPlanned }}</strong>
            <span class="k-hint">{{ d.kpis.interviewsCompleted }} terminé(s) sur la période</span>
          </div>
          <div class="panel kpi">
            <span class="k-label">Note moyenne d'entretien</span>
            <strong>{{ d.kpis.averageInterviewScore == null ? '—' : (d.kpis.averageInterviewScore | number:'1.0-1') + ' /10' }}</strong>
            <span class="k-hint">entretiens évalués</span>
          </div>
        </div>

        <section class="panel panel-pad block" aria-labelledby="evo">
          <div class="row-between head">
            <div><h2 id="evo">Évolution des candidatures</h2><p class="muted">Nouvelles candidatures {{ d.bucket === 'DAY' ? 'par jour' : 'par semaine (début de semaine)' }}</p></div>
            <span class="tag">{{ d.kpis.newApplications.value }} sur {{ d.days }} jours</span>
          </div>
          <app-line-chart [points]="d.applicationsOverTime" ariaLabel="Évolution du nombre de candidatures" />
        </section>

        <div class="grid2">
          <section class="panel panel-pad" aria-labelledby="fun">
            <div class="head"><h2 id="fun">Parcours des candidatures</h2><p class="muted">Statut actuel des candidatures de la période</p></div>
            <app-bar-list [items]="d.funnel" [labels]="statusLabels" />
          </section>
          <section class="panel panel-pad" aria-labelledby="tj">
            <div class="head"><h2 id="tj">Offres les plus demandées</h2><p class="muted">Candidatures reçues sur la période</p></div>
            <app-bar-list [items]="d.topJobs" color="linear-gradient(90deg, #785ac4, #a891e0)" />
          </section>
        </div>

        <div class="grid2">
          <section class="panel panel-pad" aria-labelledby="sk">
            <div class="head"><h2 id="sk">Compétences les plus demandées</h2><p class="muted">Compétences obligatoires de vos offres</p></div>
            <app-bar-list [items]="d.topSkills" color="linear-gradient(90deg, #4a78b9, #86aee0)" />
          </section>
          <section class="panel panel-pad" aria-labelledby="iv">
            <div class="head"><h2 id="iv">Entretiens</h2><p class="muted">Entretiens non annulés {{ d.bucket === 'DAY' ? 'par jour' : 'par semaine' }}</p></div>
            <app-line-chart [points]="d.interviewsOverTime" color="#e9a144" [height]="180" ariaLabel="Évolution du nombre d'entretiens" />
          </section>
        </div>

        <section class="panel panel-pad block ml" aria-labelledby="mlh">
          <div class="row-between head">
            <div><h2 id="mlh">Résultats du matching IA</h2>
              <p class="muted">Derniers scores calculés par le service ML. Indicatifs : la décision reste celle du recruteur.</p></div>
            <a mat-stroked-button routerLink="/matching"><mat-icon>query_stats</mat-icon>Ouvrir le matching</a>
          </div>

          @if (d.ml.analyzed === 0) {
            <div class="empty-ml"><mat-icon>analytics</mat-icon><p>Aucune candidature n'a encore été analysée. Lancez une analyse depuis la page Matching CV.</p></div>
          } @else {
            <div class="ml-top">
              <app-donut [value]="d.ml.coveragePct" caption="analysées" ariaLabel="Part des candidatures analysées" />
              <div class="ml-facts">
                <div><b>{{ d.ml.analyzed }}</b><span>candidatures analysées sur {{ d.ml.totalApplications }}</span></div>
                <div><b>{{ d.ml.averageScore == null ? '—' : (d.ml.averageScore | number:'1.0-1') }}</b><span>score moyen /100</span></div>
                <div><b>{{ d.ml.medianScore == null ? '—' : (d.ml.medianScore | number:'1.0-1') }}</b><span>score médian /100</span></div>
                <div><b>{{ d.ml.notEvaluable }}</b><span>CV non évaluables (texte illisible)</span></div>
              </div>
            </div>
            <div class="grid2 inner">
              <div>
                <h3>Répartition des scores</h3>
                <app-column-chart [items]="d.ml.distribution" ariaLabel="Répartition des scores de matching" />
              </div>
              <div>
                <h3>Score moyen par offre</h3>
                <app-bar-list [items]="d.ml.averageByJob" [max]="100" />
                <h3 class="spaced">Score moyen selon le statut actuel</h3>
                <app-bar-list [items]="d.ml.averageByStatus" [max]="100" [labels]="statusLabels" color="linear-gradient(90deg, #e9a144, #f1c27d)" />
                <p class="note">Simple observation : les décisions humaines restent la référence et le score ne les remplace pas.</p>
              </div>
            </div>
            <div class="versions">
              <span class="muted">Versions du modèle utilisées :</span>
              @for (v of d.ml.modelVersions; track v.label) { <span class="tag tag--soft">{{ v.label }} · {{ v.value }}</span> }
            </div>
          }
        </section>

        @if (d.notifications; as n) {
          <section class="panel panel-pad block" aria-labelledby="nt">
            <div class="row-between head">
              <div><h2 id="nt">Notifications e-mail</h2><p class="muted">Messages aux candidats sur la période (administrateur)</p></div>
            </div>
            <div class="ml-facts notif">
              <div><b>{{ n.sent }}</b><span>envoyées</span></div>
              <div><b [class.bad]="n.failed > 0">{{ n.failed }}</b><span>en échec</span></div>
              <div><b>{{ n.skipped }}</b><span>non envoyées (désactivées ou SMTP absent)</span></div>
            </div>
            <app-bar-list [items]="n.byType" [labels]="notificationLabels" color="linear-gradient(90deg, #15989a, #4ebcb1)" />
          </section>
        }

        <p class="muted foot">Données calculées le {{ d.generatedAt | date:'d MMM yyyy, HH:mm' }} · période de {{ d.days }} jours · périmètre : {{ auth.role() === 'ADMIN' ? 'toute la plateforme' : 'vos offres' }}</p>
       }
      }
    </div>`,
  styles: [`
    .kpis { display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: 16px; margin-bottom: 18px; }
    .kpi { padding: 20px 22px; display: grid; gap: 6px; align-content: start; }
    .k-label { color: var(--muted); font-size: 13px; }
    .kpi strong { font: 800 30px/1.05 var(--font-display); letter-spacing: -0.04em; color: var(--ink); }
    .k-hint { color: var(--muted); font-size: 12px; line-height: 1.4; }
    .delta { font-size: 12.5px; font-weight: 700; color: var(--muted); }
    .delta.up { color: #257b55; } .delta.down { color: var(--coral); }
    .block { margin-bottom: 18px; }
    .grid2 { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 18px; margin-bottom: 18px; }
    .grid2.inner { margin: 22px 0 0; gap: 28px; }
    @media (max-width: 900px) { .grid2 { grid-template-columns: 1fr; } }
    .head { margin-bottom: 20px; }
    .head h2 { font-size: 18px; }
    .head p { margin: 4px 0 0; font-size: 13px; }
    h3 { font-size: 14px; margin: 0 0 14px; color: var(--ink); }
    h3.spaced { margin-top: 26px; }
    .ml-top { display: flex; gap: 32px; align-items: center; flex-wrap: wrap; }
    .ml-facts { display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr)); gap: 18px; flex: 1; min-width: 260px; }
    .ml-facts b { display: block; font: 800 26px/1.1 var(--font-display); color: var(--ink); }
    .ml-facts b.bad { color: var(--coral); }
    .ml-facts span { color: var(--muted); font-size: 12.5px; }
    .notif { margin-bottom: 22px; }
    .note { margin: 14px 0 0; font-size: 12.5px; color: var(--muted); }
    .versions { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; margin-top: 24px; padding-top: 16px; border-top: 1px solid #edf1f1; font-size: 13px; }
    .empty-ml { display: flex; gap: 12px; align-items: center; color: var(--muted); background: #f5fbfa; border: 1px dashed #a9cfcb; border-radius: 12px; padding: 18px; }
    .empty-ml p { margin: 0; }
    .err { display: flex; gap: 16px; align-items: center; flex-wrap: wrap; }
    .err p { margin: 2px 0 0; }
    .foot { font-size: 12.5px; margin-top: 4px; }
    mat-button-toggle-group { --mat-standard-button-toggle-shape: 10px; background: #fff; }
  `]
})
export class AnalyticsComponent implements OnInit {
  private api = inject(ApiService);
  auth = inject(AuthService);

  readonly periods = [{ v: 30, l: '30 jours' }, { v: 90, l: '3 mois' }, { v: 180, l: '6 mois' }, { v: 365, l: '1 an' }];
  readonly statusLabels: Record<string, string> = APPLICATION_LABEL;
  readonly notificationLabels = NOTIFICATION_LABEL;

  days = signal(90);
  data = signal<Analytics | null>(null);
  loading = signal(false);
  error = signal('');

  ngOnInit(): void { this.load(); }

  setDays(v: number): void { this.days.set(v); this.load(); }

  load(): void {
    this.loading.set(true);
    this.error.set('');
    this.api.analytics(this.days()).subscribe({
      next: d => { this.data.set(d); this.loading.set(false); },
      error: e => { this.error.set(errorMessage(e)); this.loading.set(false); }
    });
  }

  deltaText(k: Kpi): string {
    if (k.deltaPct == null) return k.value > 0 ? 'Nouvelle activité (période précédente vide)' : 'Aucune activité';
    const sign = k.deltaPct > 0 ? '▲ +' : k.deltaPct < 0 ? '▼ ' : '';
    return `${sign}${k.deltaPct.toString().replace('.', ',')} % vs période précédente (${k.previous})`;
  }
}
