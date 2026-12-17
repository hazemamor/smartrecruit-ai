import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSliderModule } from '@angular/material/slider';
import { MatSnackBar } from '@angular/material/snack-bar';
import { Interview } from '../../core/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { errorMessage } from '../../core/util';
import { EmptyStateComponent } from '../../shared/empty-state.component';
import { StatusChipComponent } from '../../shared/status-chip.component';

@Component({
  selector: 'app-evaluation-dialog',
  standalone: true,
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSliderModule],
  template: `
    <h2 mat-dialog-title>Évaluer l'entretien</h2>
    <form [formGroup]="form" (ngSubmit)="send()">
      <mat-dialog-content class="dialog-form">
        <p style="margin:0"><b>{{ data.candidateName }}</b><br><span class="muted">{{ data.jobTitle }}</span></p>
        <div>
          <label class="muted" id="score-label">Note globale : <b style="color:var(--brand)">{{ form.controls.score.value }} / 10</b></label>
          <mat-slider min="0" max="10" step="1" discrete style="width:100%">
            <input matSliderThumb formControlName="score" aria-labelledby="score-label">
          </mat-slider>
        </div>
        <mat-form-field>
          <mat-label>Notes pendant l'entretien</mat-label>
          <textarea matInput rows="4" formControlName="notes" maxlength="4000"></textarea>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Appréciation finale</mat-label>
          <textarea matInput rows="3" formControlName="evaluation" maxlength="4000"></textarea>
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button color="primary" [disabled]="sending()">Enregistrer l'évaluation</button>
      </mat-dialog-actions>
    </form>`
})
export class EvaluationDialogComponent {
  data = inject<Interview>(MAT_DIALOG_DATA);
  private ref = inject(MatDialogRef<EvaluationDialogComponent>);
  private api = inject(ApiService);
  private snack = inject(MatSnackBar);
  private fb = inject(NonNullableFormBuilder);

  sending = signal(false);
  form = this.fb.group({
    score: [this.data.score ?? 5, [Validators.min(0), Validators.max(10)]],
    notes: [this.data.notes ?? ''],
    evaluation: [this.data.evaluation ?? '']
  });

  send(): void {
    this.sending.set(true);
    this.api.evaluateInterview(this.data.id, this.form.getRawValue()).subscribe({
      next: () => this.ref.close(true),
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.sending.set(false); }
    });
  }
}

@Component({
  selector: 'app-interviews',
  standalone: true,
  imports: [DatePipe, MatButtonModule, MatIconModule, MatProgressSpinnerModule, StatusChipComponent, EmptyStateComponent],
  template: `
    <div class="page" style="max-width:900px">
      <header class="page-head">
        <div>
          <span class="eyebrow">ENTRETIENS</span>
          <h1>Entretiens</h1>
          <p>{{ auth.isStaff() ? 'Planifiez depuis la page Candidatures, évaluez ici.' : 'Retrouvez vos convocations.' }}</p>
        </div>
      </header>

      @if (loading()) {
        <div class="loading"><mat-spinner diameter="36" /></div>
      } @else if (items().length === 0) {
        <div class="panel"><app-empty-state icon="event_busy" title="Aucun entretien"
          [text]="auth.isStaff() ? 'Planifiez un entretien depuis une candidature.' : 'Vous serez notifié ici dès qu\\'un recruteur vous convoquera.'" /></div>
      } @else {
        <section class="panel">
          @for (iv of items(); track iv.id) {
            <div class="iv-row">
              <div class="date-tile" aria-hidden="true"><b>{{ iv.scheduledAt | date:'d' }}</b><small>{{ iv.scheduledAt | date:'MMM' }}</small></div>
              <div style="min-width:0">
                <span class="cell-main">{{ auth.role() === 'CANDIDATE' ? iv.jobTitle : iv.candidateName }}</span>
                <div class="meta">
                  @if (auth.role() !== 'CANDIDATE') { <span>{{ iv.jobTitle }}</span> }
                  <span><mat-icon>schedule</mat-icon>{{ iv.scheduledAt | date:'EEEE HH:mm' }}</span>
                  <span><mat-icon>videocam</mat-icon>{{ iv.format }}</span>
                  @if (iv.location) { <span><mat-icon>place</mat-icon>{{ iv.location }}</span> }
                </div>
              </div>
              <div class="row">
                @if (iv.status === 'COMPLETED' && iv.score !== null && iv.score !== undefined && auth.isStaff()) { <span class="score">{{ iv.score }}/10</span> }
                <app-status-chip [status]="iv.status" />
                @if (auth.isStaff() && iv.status !== 'CANCELLED') {
                  <button mat-stroked-button (click)="evaluate(iv)">{{ iv.status === 'COMPLETED' ? 'Modifier' : 'Évaluer' }}</button>
                }
                @if (auth.isStaff() && iv.status === 'SCHEDULED') { <button mat-button (click)="cancel(iv)">Annuler</button> }
              </div>
            </div>
          }
        </section>
      }
    </div>`
})
export class InterviewsComponent implements OnInit {
  auth = inject(AuthService);
  private api = inject(ApiService);
  private dialog = inject(MatDialog);
  private snack = inject(MatSnackBar);

  items = signal<Interview[]>([]);
  loading = signal(true);

  ngOnInit(): void { this.load(); }

  load(): void {
    this.api.interviews({ size: 50 }).subscribe({
      next: p => { this.items.set(p.content); this.loading.set(false); },
      error: () => this.loading.set(false)
    });
  }

  evaluate(iv: Interview): void {
    this.dialog.open(EvaluationDialogComponent, { data: iv, width: '500px' }).afterClosed()
      .subscribe(ok => { if (ok) { this.snack.open('Évaluation enregistrée', 'OK'); this.load(); } });
  }

  cancel(iv: Interview): void {
    if (!confirm('Annuler cet entretien ?')) return;
    this.api.setInterviewStatus(iv.id, 'CANCELLED').subscribe({
      next: () => { this.snack.open('Entretien annulé', 'OK'); this.load(); },
      error: e => this.snack.open(errorMessage(e), 'OK')
    });
  }
}
