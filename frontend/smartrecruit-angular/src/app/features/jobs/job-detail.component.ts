import { DatePipe } from '@angular/common';
import { Component, Input, OnInit, inject, signal } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Job, Resume } from '../../core/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { errorMessage } from '../../core/util';
import { StatusChipComponent } from '../../shared/status-chip.component';

@Component({
  selector: 'app-apply-dialog',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule, MatProgressSpinnerModule],
  template: `
    <h2 mat-dialog-title>Postuler à « {{ data.title }} »</h2>
    <mat-dialog-content class="dialog-form">
      @if (loading()) {
        <div class="loading"><mat-spinner diameter="28" /></div>
      } @else if (resumes().length === 0) {
        <p>Ajoutez d'abord un CV au format PDF pour pouvoir postuler.</p>
        <a mat-stroked-button routerLink="/resumes" mat-dialog-close>Ajouter un CV</a>
      } @else {
        <mat-form-field>
          <mat-label>CV à envoyer</mat-label>
          <mat-select [formControl]="resume">
            @for (r of resumes(); track r.id) { <mat-option [value]="r.id">{{ r.originalName }} (version {{ r.version }})</mat-option> }
          </mat-select>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Message au recruteur (facultatif)</mat-label>
          <textarea matInput rows="5" maxlength="4000" [formControl]="letter"></textarea>
        </mat-form-field>
      }
    </mat-dialog-content>
    <mat-dialog-actions align="end">
      <button mat-button mat-dialog-close>Annuler</button>
      <button mat-flat-button color="primary" [disabled]="!resume.value || sending()" (click)="send()">Envoyer ma candidature</button>
    </mat-dialog-actions>`
})
export class ApplyDialogComponent implements OnInit {
  data = inject<Job>(MAT_DIALOG_DATA);
  private ref = inject(MatDialogRef<ApplyDialogComponent>);
  private api = inject(ApiService);
  private snack = inject(MatSnackBar);

  resumes = signal<Resume[]>([]);
  loading = signal(true);
  sending = signal(false);
  resume = new FormControl<number | null>(null);
  letter = new FormControl('', { nonNullable: true });

  ngOnInit(): void {
    this.api.resumes().subscribe({
      next: r => { this.resumes.set(r); this.resume.setValue(r[0]?.id ?? null); this.loading.set(false); },
      error: () => this.loading.set(false)
    });
  }

  send(): void {
    this.sending.set(true);
    this.api.apply({ jobId: this.data.id, resumeId: this.resume.value!, coverLetter: this.letter.value }).subscribe({
      next: () => this.ref.close(true),
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.sending.set(false); }
    });
  }
}

@Component({
  selector: 'app-job-detail',
  standalone: true,
  imports: [DatePipe, RouterLink, MatButtonModule, MatIconModule, MatProgressSpinnerModule, StatusChipComponent],
  template: `
    <div class="page">
      <a routerLink="/jobs" class="muted"><mat-icon style="vertical-align:-6px">arrow_back</mat-icon> Retour aux offres</a>

      @if (job(); as j) {
        <header class="page-head" style="margin-top:14px">
          <div>
            <div class="row" style="margin-bottom:8px">
              @if (auth.isStaff()) { <app-status-chip [status]="j.status" /> }
            </div>
            <h1>{{ j.title }}</h1>
            <div class="meta" style="margin-top:10px">
              @if (j.department) { <span><mat-icon>business</mat-icon>{{ j.department }}</span> }
              @if (j.location) { <span><mat-icon>place</mat-icon>{{ j.location }}</span> }
              @if (j.contractType) { <span><mat-icon>badge</mat-icon>{{ j.contractType }}</span> }
            </div>
          </div>
        </header>

        <div class="detail-grid">
          <div class="stack">
            <section class="panel panel-pad">
              <h2 style="font-size:20px;margin-bottom:12px">Description du poste</h2>
              <p class="prose" style="margin:0">{{ j.description }}</p>
            </section>
            <section class="panel panel-pad">
              <h2 style="font-size:20px;margin-bottom:12px">Compétences</h2>
              <p class="muted" style="margin:0 0 6px">Obligatoires</p>
              <div class="tags" style="margin:0 0 16px">
                @for (s of j.requiredSkills; track s) { <span class="tag">{{ s }}</span> } @empty { <span class="muted">Non précisées</span> }
              </div>
              @if (j.niceToHaveSkills.length) {
                <p class="muted" style="margin:0 0 6px">Souhaitées</p>
                <div class="tags" style="margin:0">@for (s of j.niceToHaveSkills; track s) { <span class="tag tag--soft">{{ s }}</span> }</div>
              }
            </section>
          </div>

          <aside class="panel panel-pad stack">
            @if (auth.role() === 'CANDIDATE') {
              <button mat-flat-button color="primary" class="cta" (click)="apply(j)" [disabled]="j.status !== 'PUBLISHED'">Postuler</button>
            } @else {
              @if (j.status === 'DRAFT') { <button mat-flat-button color="primary" (click)="publish(j)">Publier l'offre</button> }
              @if (j.status === 'PUBLISHED') { <button mat-stroked-button (click)="close(j)">Clôturer l'offre</button> }
              @if (j.status !== 'CLOSED') { <a mat-stroked-button [routerLink]="['/jobs', j.id, 'edit']"><mat-icon>edit</mat-icon>Modifier</a> }
              <a mat-button [routerLink]="['/applications']" [queryParams]="{ jobId: j.id }"><mat-icon>assignment_ind</mat-icon>Voir les candidatures</a>
            }
            <dl class="kv kv-wrap">
              @if (j.experienceLevel) { <div><dt>Expérience</dt><dd>{{ j.experienceLevel }}</dd></div> }
              @if (j.educationLevel) { <div><dt>Niveau d'études</dt><dd>{{ j.educationLevel }}</dd></div> }
              @if (j.deadline) { <div><dt>Date limite</dt><dd>{{ j.deadline | date:'d MMMM yyyy' }}</dd></div> }
              @if (j.publicationDate) { <div><dt>Publiée le</dt><dd>{{ j.publicationDate | date:'d MMMM yyyy' }}</dd></div> }
              <div><dt>Recruteur</dt><dd>{{ j.createdByName }}</dd></div>
            </dl>
          </aside>
        </div>
      } @else if (loading()) {
        <div class="loading"><mat-spinner diameter="36" /></div>
      }
    </div>`
})
export class JobDetailComponent implements OnInit {
  @Input() id!: string;

  auth = inject(AuthService);
  private api = inject(ApiService);
  private dialog = inject(MatDialog);
  private snack = inject(MatSnackBar);
  private router = inject(Router);

  job = signal<Job | null>(null);
  loading = signal(true);

  ngOnInit(): void {
    this.api.job(this.id).subscribe({
      next: j => { this.job.set(j); this.loading.set(false); },
      error: e => { this.snack.open(errorMessage(e, 'Offre introuvable.'), 'OK'); this.router.navigateByUrl('/jobs'); }
    });
  }

  apply(j: Job): void {
    this.dialog.open(ApplyDialogComponent, { data: j, width: '520px' }).afterClosed().subscribe(ok => {
      if (ok) { this.snack.open('Candidature envoyée', 'OK'); this.router.navigateByUrl('/applications'); }
    });
  }

  publish(j: Job): void { this.run(this.api.publishJob(j.id), 'Offre publiée'); }

  close(j: Job): void {
    if (confirm('Clôturer cette offre ? Elle n\'acceptera plus de candidatures.')) this.run(this.api.closeJob(j.id), 'Offre clôturée');
  }

  private run(req: ReturnType<ApiService['publishJob']>, ok: string): void {
    req.subscribe({
      next: j => { this.job.set(j); this.snack.open(ok, 'OK'); },
      error: e => this.snack.open(errorMessage(e), 'OK')
    });
  }
}
