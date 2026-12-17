import { DatePipe } from '@angular/common';
import { Component, Input, OnInit, computed, inject, signal } from '@angular/core';
import { FormControl, NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MAT_DIALOG_DATA, MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { MatTooltipModule } from '@angular/material/tooltip';
import { APPLICATION_LABEL, INTERVIEW_FORMATS } from '../../core/labels';
import { Application, ApplicationStatus } from '../../core/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { errorMessage } from '../../core/util';
import { EmptyStateComponent } from '../../shared/empty-state.component';
import { PipelineComponent } from '../../shared/pipeline.component';

@Component({
  selector: 'app-schedule-dialog',
  standalone: true,
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  template: `
    <h2 mat-dialog-title>Planifier un entretien</h2>
    <form [formGroup]="form" (ngSubmit)="send()">
      <mat-dialog-content class="dialog-form">
        <p style="margin:0"><b>{{ data.candidateName }}</b><br><span class="muted">{{ data.jobTitle }}</span></p>
        <mat-form-field>
          <mat-label>Date et heure</mat-label>
          <input matInput type="datetime-local" formControlName="when" [min]="min">
          @if (form.controls.when.touched && form.controls.when.invalid) { <mat-error>Choisissez une date future.</mat-error> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>Format</mat-label>
          <mat-select formControlName="format">@for (f of formats; track f) { <mat-option [value]="f">{{ f }}</mat-option> }</mat-select>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Lieu ou lien de visioconférence</mat-label>
          <input matInput formControlName="location" maxlength="255">
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button color="primary" [disabled]="sending()">Planifier</button>
      </mat-dialog-actions>
    </form>`
})
export class ScheduleDialogComponent {
  data = inject<{ applicationId: number; candidateName: string; jobTitle: string }>(MAT_DIALOG_DATA);
  private ref = inject(MatDialogRef<ScheduleDialogComponent>);
  private api = inject(ApiService);
  private snack = inject(MatSnackBar);
  private fb = inject(NonNullableFormBuilder);

  formats = INTERVIEW_FORMATS;
  sending = signal(false);
  min = new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 16);
  form = this.fb.group({ when: ['', Validators.required], format: ['Visio'], location: [''] });

  send(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    const v = this.form.getRawValue();
    this.sending.set(true);
    this.api.scheduleInterview({
      applicationId: this.data.applicationId, scheduledAt: new Date(v.when).toISOString(), format: v.format, location: v.location || undefined
    }).subscribe({
      next: () => this.ref.close(true),
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.sending.set(false); }
    });
  }
}

@Component({
  selector: 'app-applications',
  standalone: true,
  imports: [DatePipe, RouterLink, ReactiveFormsModule, MatButtonModule, MatFormFieldModule, MatIconModule, MatPaginatorModule,
    MatProgressSpinnerModule, MatSelectModule, MatTableModule, MatTooltipModule, PipelineComponent, EmptyStateComponent],
  template: `
    <div class="page">
      <header class="page-head">
        <div>
          <span class="eyebrow">SUIVI DES CANDIDATURES</span>
          <h1>{{ auth.isStaff() ? 'Candidatures' : 'Mes candidatures' }}</h1>
          <p>{{ auth.isStaff() ? 'Suivez chaque dossier et prenez vos décisions.' : 'Suivez l\\'avancement de chacune de vos candidatures.' }}</p>
        </div>
        @if (jobId) { <a mat-stroked-button routerLink="/applications"><mat-icon>filter_alt_off</mat-icon>Retirer le filtre par offre</a> }
      </header>

      <div class="toolbar">
        <mat-form-field style="width:230px">
          <mat-label>Étape</mat-label>
          <mat-select [formControl]="statusFilter" (selectionChange)="reload()">
            <mat-option value="">Toutes</mat-option>
            @for (s of allStatuses; track s) { <mat-option [value]="s">{{ labels[s] }}</mat-option> }
          </mat-select>
        </mat-form-field>
      </div>

      @if (loading()) {
        <div class="loading"><mat-spinner diameter="36" /></div>
      } @else if (rows().length === 0) {
        <div class="panel">
          <app-empty-state icon="assignment_late" title="Aucune candidature"
            [text]="auth.isStaff() ? 'Les candidatures reçues apparaîtront ici.' : 'Parcourez les offres et postulez en quelques clics.'">
            @if (!auth.isStaff()) { <a mat-flat-button color="primary" routerLink="/jobs">Voir les offres</a> }
          </app-empty-state>
        </div>
      } @else {
        <div class="panel table-wrap">
          <table mat-table [dataSource]="rows()">
            <ng-container matColumnDef="candidate">
              <th mat-header-cell *matHeaderCellDef>Candidat</th>
              <td mat-cell *matCellDef="let a"><span class="cell-main">{{ a.candidateName }}</span><span class="cell-sub">{{ a.candidateEmail }}</span></td>
            </ng-container>
            <ng-container matColumnDef="job">
              <th mat-header-cell *matHeaderCellDef>Offre</th>
              <td mat-cell *matCellDef="let a"><a class="cell-main" [routerLink]="['/jobs', a.jobId]">{{ a.jobTitle }}</a></td>
            </ng-container>
            <ng-container matColumnDef="pipeline">
              <th mat-header-cell *matHeaderCellDef>Avancement</th>
              <td mat-cell *matCellDef="let a" style="padding:12px 16px"><app-pipeline [status]="a.status" /></td>
            </ng-container>
            <ng-container matColumnDef="decision">
              <th mat-header-cell *matHeaderCellDef>Décision</th>
              <td mat-cell *matCellDef="let a">
                <mat-form-field class="status-select">
                  <mat-select [value]="a.status" [disabled]="a.status === 'WITHDRAWN'" (selectionChange)="changeStatus(a, $event.value)" aria-label="Changer l'étape">
                    @for (s of decisionStatuses; track s) { <mat-option [value]="s">{{ labels[s] }}</mat-option> }
                  </mat-select>
                </mat-form-field>
              </td>
            </ng-container>
            <ng-container matColumnDef="date">
              <th mat-header-cell *matHeaderCellDef>Reçue le</th>
              <td mat-cell *matCellDef="let a">{{ a.createdAt | date:'d MMM yyyy' }}</td>
            </ng-container>
            <ng-container matColumnDef="actions">
              <th mat-header-cell *matHeaderCellDef><span class="sr-only">Actions</span></th>
              <td mat-cell *matCellDef="let a" style="text-align:right;white-space:nowrap">
                @if (auth.isStaff()) {
                  @if (a.resumeId) { <button mat-icon-button matTooltip="Télécharger le CV" aria-label="Télécharger le CV" (click)="download(a)"><mat-icon>download</mat-icon></button> }
                  <button mat-icon-button matTooltip="Planifier un entretien" aria-label="Planifier un entretien" [disabled]="a.status === 'WITHDRAWN' || a.status === 'REJECTED'" (click)="schedule(a)"><mat-icon>event</mat-icon></button>
                } @else if (a.status !== 'WITHDRAWN' && a.status !== 'ACCEPTED' && a.status !== 'REJECTED') {
                  <button mat-button (click)="withdraw(a)">Retirer</button>
                }
              </td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="columns()"></tr>
            <tr mat-row *matRowDef="let row; columns: columns()"></tr>
          </table>
        </div>
        <mat-paginator [length]="total()" [pageSize]="pageSize" [pageIndex]="pageIndex()" [hidePageSize]="true" (page)="onPage($event)" />
      }
    </div>`
})
export class ApplicationsComponent implements OnInit {
  @Input() jobId?: string;

  auth = inject(AuthService);
  private api = inject(ApiService);
  private dialog = inject(MatDialog);
  private snack = inject(MatSnackBar);

  labels = APPLICATION_LABEL;
  allStatuses = Object.keys(APPLICATION_LABEL) as ApplicationStatus[];
  decisionStatuses = this.allStatuses.filter(s => s !== 'WITHDRAWN');
  statusFilter = new FormControl('', { nonNullable: true });
  rows = signal<Application[]>([]);
  total = signal(0);
  pageIndex = signal(0);
  loading = signal(true);
  pageSize = 10;

  columns = computed(() => this.auth.isStaff()
    ? ['candidate', 'job', 'pipeline', 'decision', 'date', 'actions']
    : ['job', 'pipeline', 'date', 'actions']);

  ngOnInit(): void { this.load(); }

  reload(): void { this.pageIndex.set(0); this.load(); }

  load(): void {
    this.loading.set(true);
    this.api.applications({ status: this.statusFilter.value, jobId: this.jobId, page: this.pageIndex(), size: this.pageSize }).subscribe({
      next: p => { this.rows.set(p.content); this.total.set(p.page.totalElements); this.loading.set(false); },
      error: () => this.loading.set(false)
    });
  }

  onPage(e: PageEvent): void { this.pageIndex.set(e.pageIndex); this.load(); }

  changeStatus(a: Application, status: ApplicationStatus): void {
    this.api.setApplicationStatus(a.id, status).subscribe({
      next: u => { this.rows.update(r => r.map(x => (x.id === u.id ? u : x))); this.snack.open('Étape mise à jour', 'OK'); },
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.load(); }
    });
  }

  withdraw(a: Application): void {
    if (!confirm('Retirer cette candidature ? Cette action est définitive.')) return;
    this.changeStatus(a, 'WITHDRAWN');
  }

  download(a: Application): void { this.api.downloadResume(a.resumeId!, a.resumeName ?? 'cv.pdf'); }

  schedule(a: Application): void {
    this.dialog.open(ScheduleDialogComponent, {
      width: '480px', data: { applicationId: a.id, candidateName: a.candidateName, jobTitle: a.jobTitle }
    }).afterClosed().subscribe(ok => { if (ok) { this.snack.open('Entretien planifié', 'OK'); this.load(); } });
  }
}
