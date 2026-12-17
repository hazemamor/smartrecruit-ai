import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { RouterLink } from '@angular/router';
import { JobMatching, Job, MatchingResult, MlStatus } from '../../core/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { errorMessage } from '../../core/util';
import { EmptyStateComponent } from '../../shared/empty-state.component';

/**
 * Matching CV / offre (Phase 8, BF-09 et BF-10). Le score est un indicateur d'aide à l'analyse : l'écran affiche
 * toujours les critères, les compétences trouvées / manquantes, les limites et la version du modèle, et n'applique
 * aucune décision (aucun changement de statut). Une seule couleur est utilisée pour les barres : pas de « feu tricolore ».
 */
@Component({
  selector: 'app-matching',
  standalone: true,
  imports: [DatePipe, DecimalPipe, RouterLink, MatButtonModule, MatFormFieldModule, MatIconModule, MatProgressSpinnerModule,
    MatSelectModule, EmptyStateComponent],
  template: `
    <div class="page">
      <header class="page-head">
        <div>
          <span class="eyebrow">OUTILS INTELLIGENTS</span>
          <h1>Matching CV / offre</h1>
          <p>Un indicateur pour vous aider à examiner les candidatures. Vous gardez la décision.</p>
        </div>
        @if (status(); as s) {
          <span class="ml-state" [class.down]="!s.reachable">
            <mat-icon>{{ s.reachable ? 'memory' : 'cloud_off' }}</mat-icon>
            {{ s.reachable ? 'Modèle ' + s.modelVersion : 'Service de matching indisponible' }}
          </span>
        }
      </header>

      <div class="notice" role="note">
        <mat-icon>info</mat-icon>
        <span>Le score (0 à 100) compare les compétences, l'expérience, la formation et le contenu du CV à l'offre. Ce n'est ni une probabilité de réussite
        ni une mesure de la valeur d'une personne : un CV peut citer des mots-clés sans preuve de maîtrise, et un bon profil peut employer d'autres termes.</span>
      </div>

      <div class="toolbar">
        <mat-form-field style="width:360px">
          <mat-label>Offre</mat-label>
          <mat-select [value]="jobId()" (selectionChange)="onJob($event.value)">
            @for (j of jobs(); track j.id) { <mat-option [value]="j.id">{{ j.title }}</mat-option> }
          </mat-select>
        </mat-form-field>
        <button mat-flat-button color="primary" [disabled]="!jobId() || running() || status()?.reachable === false" (click)="analyze()">
          <mat-icon>query_stats</mat-icon>{{ running() ? 'Analyse en cours…' : 'Analyser les candidatures' }}
        </button>
      </div>

      @if (!jobId()) {
        <div class="panel"><app-empty-state icon="query_stats" title="Choisissez une offre" text="Les candidatures de l'offre seront comparées à ses compétences et exigences." /></div>
      } @else if (loading()) {
        <div class="loading"><mat-spinner diameter="36" /></div>
      } @else {
       @if (ranking(); as rk) {
        @if (rk.results.length === 0) {
          <div class="panel">
            <app-empty-state icon="analytics" title="Aucun résultat pour cette offre"
              [text]="rk.totalApplications === 0 ? 'Cette offre n\\'a pas encore de candidature.' : rk.totalApplications + ' candidature(s) à analyser : lancez l\\'analyse.'" />
          </div>
        } @else {
          <p class="muted count">{{ rk.analyzed }} candidature(s) avec résultat sur {{ rk.totalApplications }}. Classement par score indicatif décroissant.</p>
          <div class="layout">
            <div class="panel list" role="list">
              @for (r of rk.results; track r.id; let i = $index) {
                <button type="button" class="item" role="listitem" [class.sel]="selected()?.id === r.id" (click)="selected.set(r)">
                  <span class="rank">{{ i + 1 }}</span>
                  <span class="who">
                    <b>{{ r.candidateName }}</b>
                    <small>{{ r.score == null ? 'CV non analysable : texte insuffisant' : (r.skills.requiredMissing.length ? 'Manque : ' + r.skills.requiredMissing.join(', ') : 'Toutes les compétences obligatoires trouvées') }}</small>
                  </span>
                  <span class="score">
                    @if (r.score != null) {
                      <b>{{ r.score }}</b><small>/100</small>
                      <i class="bar"><i [style.width.%]="r.score"></i></i>
                    } @else { <small>Non évalué</small> }
                  </span>
                </button>
              }
            </div>

            <div class="panel detail">
              @if (selected(); as d) {
                <div class="row-between">
                  <div>
                    <h2>{{ d.candidateName }}</h2>
                    <p class="muted" style="margin:4px 0 0">{{ d.jobTitle }}</p>
                  </div>
                  <div class="row">
                    <a mat-stroked-button [routerLink]="['/applications']" [queryParams]="{ jobId: d.jobId }"><mat-icon>assignment_ind</mat-icon>Candidatures</a>
                    <button mat-stroked-button (click)="recompute(d)" [disabled]="runningOne()"><mat-icon>refresh</mat-icon>Recalculer</button>
                  </div>
                </div>

                <div class="big">
                  @if (d.score != null) { <b>{{ d.score }}</b><span>/100 · score indicatif</span> }
                  @else { <span>Score non calculé : texte du CV insuffisant (PDF scanné ou illisible). Relisez le CV manuellement.</span> }
                </div>

                <h3 class="sec">Détail du score</h3>
                @for (c of d.criteria; track c.key) {
                  <div class="crit" [class.off]="!c.available">
                    <div class="row-between">
                      <b>{{ c.label }}</b>
                      <span class="muted">
                        @if (c.available) { {{ (c.effectiveWeight ?? c.weight) * 100 | number:'1.0-0' }} % du score · +{{ c.contribution | number:'1.0-1' }} pts }
                        @else { Non évalué }
                      </span>
                    </div>
                    @if (c.available) { <i class="bar big-bar"><i [style.width.%]="(c.value ?? 0) * 100"></i></i> }
                    <small>{{ c.explanation }}</small>
                  </div>
                }

                <h3 class="sec">Compétences de l'offre</h3>
                <div class="skills">
                  <span class="lbl">Obligatoires</span>
                  @for (s of d.skills.requiredMatched; track s) { <span class="tag">✓ {{ s }}</span> }
                  @for (s of d.skills.requiredMissing; track s) { <span class="tag miss">✗ {{ s }}</span> }
                  @if (!d.skills.requiredMatched.length && !d.skills.requiredMissing.length) { <span class="muted">—</span> }
                </div>
                <div class="skills">
                  <span class="lbl">Souhaitées</span>
                  @for (s of d.skills.niceMatched; track s) { <span class="tag">✓ {{ s }}</span> }
                  @for (s of d.skills.niceMissing; track s) { <span class="tag miss">✗ {{ s }}</span> }
                  @if (!d.skills.niceMatched.length && !d.skills.niceMissing.length) { <span class="muted">—</span> }
                </div>

                <h3 class="sec">Limites de l'analyse</h3>
                <ul class="limits">@for (l of d.limits; track l) { <li>{{ l }}</li> }</ul>

                <p class="muted foot">Calculé le {{ d.computedAt | date:'d MMM yyyy, HH:mm' }} · modèle {{ d.modelVersion }}</p>
              } @else {
                <app-empty-state icon="touch_app" title="Sélectionnez un candidat" text="Vous verrez pourquoi il obtient ce score, ce qui manque et les limites de l'analyse." />
              }
            </div>
          </div>
        }
       }
      }
    </div>`,
  styles: [`
    .ml-state { display: inline-flex; align-items: center; gap: 6px; font-size: 13px; padding: 6px 12px; border-radius: 999px; background: var(--brand-soft); color: var(--brand); }
    .ml-state.down { background: #fbe7e9; color: #9c2430; }
    .ml-state .mat-icon { font-size: 18px; width: 18px; height: 18px; }
    .notice { display: flex; gap: 10px; align-items: flex-start; background: #fff8e8; border: 1px solid #f2dfb0; color: #6b4e0a; border-radius: 10px; padding: 12px 14px; font-size: 13.5px; margin-bottom: 18px; }
    .notice .mat-icon { flex: none; font-size: 20px; width: 20px; height: 20px; }
    .count { margin: 0 0 12px; font-size: 13.5px; }
    .layout { display: grid; grid-template-columns: minmax(280px, 0.9fr) minmax(0, 1.5fr); gap: 18px; align-items: start; }
    @media (max-width: 900px) { .layout { grid-template-columns: 1fr; } }
    .list { display: grid; padding: 6px; max-height: 70vh; overflow: auto; }
    .item { display: grid; grid-template-columns: 28px 1fr 84px; gap: 10px; align-items: center; text-align: left; padding: 12px 10px; border: 0; border-radius: 10px; background: transparent; cursor: pointer; font: inherit; color: inherit; }
    .item:hover { background: #f3f5f7; }
    .item.sel { background: var(--brand-soft); }
    .rank { color: var(--muted); font-weight: 600; text-align: center; }
    .who { display: grid; gap: 2px; min-width: 0; }
    .who small { color: var(--muted); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .score { display: grid; justify-items: end; gap: 4px; }
    .score b { font-size: 20px; font-family: var(--font-display); color: var(--ink); }
    .score small { color: var(--muted); }
    .bar { display: block; width: 100%; height: 6px; border-radius: 4px; background: #e8edf2; overflow: hidden; }
    .bar > i { display: block; height: 100%; background: var(--brand-2); border-radius: 4px; }
    .detail { padding: 22px; display: grid; gap: 6px; }
    .detail h2 { font-size: 24px; }
    .big { margin: 14px 0 4px; display: flex; align-items: baseline; gap: 8px; }
    .big b { font-size: 48px; line-height: 1; font-family: var(--font-display); color: var(--ink); }
    .big span { color: var(--muted); }
    .sec { font-size: 15px; margin: 18px 0 8px; }
    .crit { display: grid; gap: 6px; padding: 10px 0; border-bottom: 1px solid var(--line); }
    .crit.off { opacity: .7; }
    .crit small { color: var(--muted); }
    .big-bar { height: 8px; }
    .skills { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; margin-bottom: 8px; }
    .lbl { width: 92px; color: var(--muted); font-size: 13px; }
    .tag.miss { background: #fbe7e9; color: #9c2430; }
    .limits { margin: 0; padding-left: 18px; display: grid; gap: 6px; color: #4b5a6a; font-size: 13.5px; }
    .foot { font-size: 12.5px; margin: 14px 0 0; }
  `]
})
export class MatchingComponent implements OnInit {
  private api = inject(ApiService);
  private auth = inject(AuthService);
  private snack = inject(MatSnackBar);

  jobs = signal<Job[]>([]);
  jobId = signal<number | null>(null);
  ranking = signal<JobMatching | null>(null);
  selected = signal<MatchingResult | null>(null);
  status = signal<MlStatus | null>(null);
  loading = signal(false);
  running = signal(false);
  runningOne = signal(false);

  ngOnInit(): void {
    this.api.mlStatus().subscribe({ next: s => this.status.set(s), error: () => this.status.set(null) });
    this.api.jobs({ size: 100 }).subscribe({
      next: p => {
        const me = this.auth.user();
        // Un recruteur n'analyse que ses propres offres (le serveur le vérifie aussi).
        this.jobs.set(me?.role === 'ADMIN' ? p.content : p.content.filter(j => j.createdById === me?.id));
      },
      error: e => this.snack.open(errorMessage(e), 'OK')
    });
  }

  onJob(id: number): void {
    this.jobId.set(id);
    this.selected.set(null);
    this.ranking.set(null);
    this.loading.set(true);
    this.api.jobRanking(id).subscribe({
      next: r => { this.ranking.set(r); this.loading.set(false); },
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.loading.set(false); }
    });
  }

  analyze(): void {
    const id = this.jobId();
    if (!id) return;
    this.running.set(true);
    this.api.matchJob(id).subscribe({
      next: r => {
        this.ranking.set(r);
        const keep = this.selected()?.applicationId;
        this.selected.set(r.results.find(x => x.applicationId === keep) ?? null);
        this.running.set(false);
        this.snack.open(`${r.analyzed} candidature(s) analysée(s)`, 'OK');
      },
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.running.set(false); this.refreshStatus(); }
    });
  }

  recompute(current: MatchingResult): void {
    this.runningOne.set(true);
    this.api.matchApplication(current.applicationId).subscribe({
      next: fresh => {
        this.ranking.update(rk => rk && ({
          ...rk,
          results: [...rk.results.filter(x => x.applicationId !== fresh.applicationId), fresh]
            .sort((a, b) => (b.score ?? -1) - (a.score ?? -1) || a.candidateName.localeCompare(b.candidateName))
        }));
        this.selected.set(fresh);
        this.runningOne.set(false);
      },
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.runningOne.set(false); this.refreshStatus(); }
    });
  }

  private refreshStatus(): void {
    this.api.mlStatus().subscribe({ next: s => this.status.set(s), error: () => this.status.set(null) });
  }
}
