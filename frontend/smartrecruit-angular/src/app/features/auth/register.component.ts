import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { AuthService } from '../../core/services/auth.service';
import { AuthLayoutComponent } from '../../shared/auth-layout.component';

@Component({
  selector: 'app-register',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, MatFormFieldModule, MatInputModule, MatButtonModule, MatProgressSpinnerModule, AuthLayoutComponent],
  template: `
    <app-auth-layout>
      <h2>Créer un compte</h2>
      <p class="muted">Candidat : consultez les offres et suivez vos candidatures.</p>
      <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
        @if (error()) { <div class="form-error" role="alert">{{ error() }}</div> }
        <mat-form-field>
          <mat-label>Nom complet</mat-label>
          <input matInput formControlName="fullName" autocomplete="name">
          @if (form.controls.fullName.touched && form.controls.fullName.invalid) { <mat-error>Le nom est requis.</mat-error> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>Adresse e-mail</mat-label>
          <input matInput type="email" formControlName="email" autocomplete="email">
          @if (form.controls.email.touched && form.controls.email.invalid) { <mat-error>Saisissez une adresse e-mail valide.</mat-error> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>Mot de passe</mat-label>
          <input matInput type="password" formControlName="password" autocomplete="new-password">
          <mat-hint>8 caractères minimum</mat-hint>
          @if (form.controls.password.touched && form.controls.password.invalid) { <mat-error>Utilisez au moins 8 caractères.</mat-error> }
        </mat-form-field>
        <button mat-flat-button color="primary" class="full cta" [disabled]="loading()">
          @if (loading()) { <mat-spinner diameter="20" /> } @else { Créer mon compte }
        </button>
      </form>
      <p class="muted" style="margin-top:22px">Déjà inscrit ? <a routerLink="/login">Se connecter</a></p>
    </app-auth-layout>`
})
export class RegisterComponent {
  private fb = inject(NonNullableFormBuilder);
  private auth = inject(AuthService);
  private router = inject(Router);

  form = this.fb.group({
    fullName: ['', [Validators.required, Validators.maxLength(150)]],
    email: ['', [Validators.required, Validators.email]],
    password: ['', [Validators.required, Validators.minLength(8)]]
  });
  loading = signal(false);
  error = signal('');

  submit(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.loading.set(true);
    this.error.set('');
    this.auth.register(this.form.getRawValue()).subscribe({
      next: () => this.router.navigateByUrl('/dashboard'),
      error: e => {
        const fields = e.error?.errors ? Object.values(e.error.errors).join(' ') : '';
        this.error.set(fields || e.error?.message || 'Inscription impossible.');
        this.loading.set(false);
      }
    });
  }
}
