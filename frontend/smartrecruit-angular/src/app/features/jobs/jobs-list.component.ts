import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { debounceTime, merge } from 'rxjs';
import { Job } from '../../core/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { EmptyStateComponent } from '../../shared/empty-state.component';
import { StatusChipComponent } from '../../shared/status-chip.component';

@Component({
  selector: 'app-jobs-list',
  standalone: true,
  imports: [RouterLink, ReactiveFormsModule, DatePipe, MatButtonModule, MatFormFieldModule, MatIconModule, MatInputModule,
    MatPaginatorModule, MatProgressSpinnerModule, MatSelectModule, StatusChipComponent, EmptyStateComponent],
  template: `
    <div class="page">
      <header class="page-head">
        <div>
          <span class="eyebrow">OFFRES D'EMPLOI</span>
          <h1>{{ auth.isStaff() ? 'Offres' : 'Offres d\\'emploi' }}</h1>
          <p>{{ auth.isStaff() ? 'Créez, publiez et clôturez vos offres.' : 'Trouvez le poste qui vous correspond.' }}</p>
        </div>
        @if (auth.isStaff()) { <a mat-flat-button color="primary" routerLink="/jobs/new"><mat-icon>add</mat-icon>Nouvelle offre</a> }
      </header>

      <div class="toolbar">
        <mat-form-field class="grow">
          <mat-label>Rechercher un poste, un département, un lieu</mat-label>
          <mat-icon matPrefix>search</mat-icon>
          <input matInput [formControl]="q">
        </mat-form-field>
        @if (auth.isStaff()) {
          <mat-form-field style="width:200px">
            <mat-label>Statut</mat-label>
            <mat-select [formControl]="status">
              <mat-option value="">Tous</mat-option>
              <mat-option value="DRAFT">Brouillon</mat-option>
              <mat-option value="PUBLISHED">Publiée</mat-option>
              <mat-option value="CLOSED">Clôturée</mat-option>
            </mat-select>
          </mat-form-field>
        }
      </div>

      @if (loading()) {
        <div class="loading"><mat-spinner diameter="36" /></div>
      } @else if (jobs().length === 0) {
        <div class="panel">
          <app-empty-state icon="work_off" title="Aucune offre trouvée"
            [text]="auth.isStaff() ? 'Créez votre première offre pour recevoir des candidatures.' : 'Modifiez votre recherche ou revenez plus tard.'">
            @if (auth.isStaff()) { <a mat-flat-button color="primary" routerLink="/jobs/new">Créer une offre</a> }
          </app-empty-state>
        </div>
      } @else {
        <div class="job-grid">
          @for (j of jobs(); track j.id) {
            <a class="job-row" [routerLink]="['/jobs', j.id]">
              <div>
                <h3>{{ j.title }}</h3>
                <div class="meta">
                  @if (j.department) { <span><mat-icon>business</mat-icon>{{ j.department }}</span> }
                  @if (j.location) { <span><mat-icon>place</mat-icon>{{ j.location }}</span> }
                  @if (j.contractType) { <span><mat-icon>badge</mat-icon>{{ j.contractType }}</span> }
                </div>
                <div class="tags">
                  @for (s of j.requiredSkills.slice(0, 5); track s) { <span class="tag">{{ s }}</span> }
                  @if (j.requiredSkills.length > 5) { <span class="tag tag--soft">+{{ j.requiredSkills.length - 5 }}</span> }
                </div>
              </div>
              <div class="job-side">
                @if (auth.isStaff()) { <app-status-chip [status]="j.status" /> }
                @if (j.deadline) { <span class="muted">Avant le {{ j.deadline | date:'d MMM yyyy' }}</span> }
              </div>
            </a>
          }
        </div>
        <mat-paginator [length]="total()" [pageSize]="pageSize" [pageIndex]="pageIndex()" [hidePageSize]="true" (page)="onPage($event)" />
      }
    </div>`
})
export class JobsListComponent implements OnInit {
  auth = inject(AuthService);
  private api = inject(ApiService);

  q = new FormControl('', { nonNullable: true });
  status = new FormControl('', { nonNullable: true });
  jobs = signal<Job[]>([]);
  total = signal(0);
  pageIndex = signal(0);
  loading = signal(true);
  pageSize = 9;

  constructor() {
    merge(this.q.valueChanges.pipe(debounceTime(300)), this.status.valueChanges)
      .pipe(takeUntilDestroyed())
      .subscribe(() => { this.pageIndex.set(0); this.load(); });
  }

  ngOnInit(): void { this.load(); }

  load(): void {
    this.loading.set(true);
    this.api.jobs({ q: this.q.value, status: this.status.value, page: this.pageIndex(), size: this.pageSize }).subscribe({
      next: p => { this.jobs.set(p.content); this.total.set(p.page.totalElements); this.loading.set(false); },
      error: () => this.loading.set(false)
    });
  }

  onPage(e: PageEvent): void { this.pageIndex.set(e.pageIndex); this.load(); }
}
