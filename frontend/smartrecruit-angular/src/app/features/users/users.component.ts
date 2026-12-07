import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { MatButtonModule } from '@angular/material/button';
import { MatDialog, MatDialogModule, MatDialogRef } from '@angular/material/dialog';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatPaginatorModule, PageEvent } from '@angular/material/paginator';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { MatSelectModule } from '@angular/material/select';
import { MatSlideToggleModule } from '@angular/material/slide-toggle';
import { MatSnackBar } from '@angular/material/snack-bar';
import { MatTableModule } from '@angular/material/table';
import { ROLE_LABEL } from '../../core/labels';
import { Role, User } from '../../core/models';
import { ApiService } from '../../core/services/api.service';
import { AuthService } from '../../core/services/auth.service';
import { errorMessage } from '../../core/util';

@Component({
  selector: 'app-user-dialog',
  standalone: true,
  imports: [ReactiveFormsModule, MatButtonModule, MatDialogModule, MatFormFieldModule, MatInputModule, MatSelectModule],
  template: `
    <h2 mat-dialog-title>Nouveau compte</h2>
    <form [formGroup]="form" (ngSubmit)="send()" novalidate>
      <mat-dialog-content class="dialog-form">
        <mat-form-field><mat-label>Nom complet</mat-label><input matInput formControlName="fullName"></mat-form-field>
        <mat-form-field><mat-label>Adresse e-mail</mat-label><input matInput type="email" formControlName="email"></mat-form-field>
        <mat-form-field>
          <mat-label>Mot de passe provisoire</mat-label>
          <input matInput type="password" formControlName="password" autocomplete="new-password">
          <mat-hint>8 caractères minimum</mat-hint>
        </mat-form-field>
        <mat-form-field>
          <mat-label>Rôle</mat-label>
          <mat-select formControlName="role">@for (r of roles; track r) { <mat-option [value]="r">{{ labels[r] }}</mat-option> }</mat-select>
        </mat-form-field>
      </mat-dialog-content>
      <mat-dialog-actions align="end">
        <button mat-button type="button" mat-dialog-close>Annuler</button>
        <button mat-flat-button color="primary" [disabled]="sending()">Créer le compte</button>
      </mat-dialog-actions>
    </form>`
})
export class UserDialogComponent {
  private ref = inject(MatDialogRef<UserDialogComponent>);
  private api = inject(ApiService);
  private snack = inject(MatSnackBar);
  private fb = inject(NonNullableFormBuilder);

  labels = ROLE_LABEL;
  roles: Role[] = ['RECRUITER', 'ADMIN', 'CANDIDATE'];
  sending = signal(false);
  form = this.fb.group({
    fullName: ['', Validators.required],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8)]],
    role: ['RECRUITER' as Role]
  });

  send(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.sending.set(true);
    this.api.createUser(this.form.getRawValue()).subscribe({
      next: () => this.ref.close(true),
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.sending.set(false); }
    });
  }
}

@Component({
  selector: 'app-users',
  standalone: true,
  imports: [DatePipe, MatButtonModule, MatIconModule, MatPaginatorModule, MatProgressSpinnerModule, MatSelectModule,
    MatSlideToggleModule, MatTableModule],
  template: `
    <div class="page">
      <header class="page-head">
        <div><h1>Utilisateurs</h1><p>Gérez les comptes, les rôles et l'accès à la plateforme.</p></div>
        <button mat-flat-button color="primary" (click)="create()"><mat-icon>person_add</mat-icon>Nouveau compte</button>
      </header>

      @if (loading()) {
        <div class="loading"><mat-spinner diameter="36" /></div>
      } @else {
        <div class="panel table-wrap">
          <table mat-table [dataSource]="rows()">
            <ng-container matColumnDef="name">
              <th mat-header-cell *matHeaderCellDef>Utilisateur</th>
              <td mat-cell *matCellDef="let u"><span class="cell-main">{{ u.fullName }}</span><span class="cell-sub">{{ u.email }}</span></td>
            </ng-container>
            <ng-container matColumnDef="role">
              <th mat-header-cell *matHeaderCellDef>Rôle</th>
              <td mat-cell *matCellDef="let u">
                <mat-form-field class="status-select">
                  <mat-select [value]="u.role" [disabled]="u.id === me()?.id" (selectionChange)="update(u, { role: $event.value })" aria-label="Changer le rôle">
                    @for (r of roles; track r) { <mat-option [value]="r">{{ labels[r] }}</mat-option> }
                  </mat-select>
                </mat-form-field>
              </td>
            </ng-container>
            <ng-container matColumnDef="enabled">
              <th mat-header-cell *matHeaderCellDef>Accès</th>
              <td mat-cell *matCellDef="let u">
                <mat-slide-toggle [checked]="u.enabled" [disabled]="u.id === me()?.id" (change)="update(u, { enabled: $event.checked })">{{ u.enabled ? 'Actif' : 'Suspendu' }}</mat-slide-toggle>
              </td>
            </ng-container>
            <ng-container matColumnDef="date">
              <th mat-header-cell *matHeaderCellDef>Créé le</th>
              <td mat-cell *matCellDef="let u">{{ u.createdAt | date:'d MMM yyyy' }}</td>
            </ng-container>
            <tr mat-header-row *matHeaderRowDef="columns"></tr>
            <tr mat-row *matRowDef="let row; columns: columns"></tr>
          </table>
        </div>
        <mat-paginator [length]="total()" [pageSize]="pageSize" [pageIndex]="pageIndex()" [hidePageSize]="true" (page)="onPage($event)" />
      }
    </div>`
})
export class UsersComponent implements OnInit {
  private api = inject(ApiService);
  private dialog = inject(MatDialog);
  private snack = inject(MatSnackBar);
  me = inject(AuthService).user;

  labels = ROLE_LABEL;
  roles: Role[] = ['ADMIN', 'RECRUITER', 'CANDIDATE'];
  columns = ['name', 'role', 'enabled', 'date'];
  rows = signal<User[]>([]);
  total = signal(0);
  pageIndex = signal(0);
  loading = signal(true);
  pageSize = 15;

  ngOnInit(): void { this.load(); }

  load(): void {
    this.api.users({ page: this.pageIndex(), size: this.pageSize }).subscribe({
      next: p => { this.rows.set(p.content); this.total.set(p.page.totalElements); this.loading.set(false); },
      error: () => this.loading.set(false)
    });
  }

  onPage(e: PageEvent): void { this.pageIndex.set(e.pageIndex); this.load(); }

  update(u: User, patch: { role?: Role; enabled?: boolean }): void {
    this.api.updateUser(u.id, patch).subscribe({
      next: n => { this.rows.update(r => r.map(x => (x.id === n.id ? n : x))); this.snack.open('Compte mis à jour', 'OK'); },
      error: e => { this.snack.open(errorMessage(e), 'OK'); this.load(); }
    });
  }

  create(): void {
    this.dialog.open(UserDialogComponent, { width: '480px' }).afterClosed()
      .subscribe(ok => { if (ok) { this.snack.open('Compte créé', 'OK'); this.load(); } });
  }
}
