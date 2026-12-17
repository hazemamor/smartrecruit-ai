import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { MatButtonModule } from '@angular/material/button';
import { MatFormFieldModule } from '@angular/material/form-field';
import { MatIconModule } from '@angular/material/icon';
import { MatInputModule } from '@angular/material/input';
import { MatProgressSpinnerModule } from '@angular/material/progress-spinner';
import { AuthService } from '../../core/services/auth.service';
import { AuthLayoutComponent } from '../../shared/auth-layout.component';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [ReactiveFormsModule, RouterLink, MatFormFieldModule, MatInputModule, MatButtonModule, MatIconModule, MatProgressSpinnerModule, AuthLayoutComponent],
  template: `
    <app-auth-layout>
      <span class="mini">RAVI DE VOUS REVOIR</span>
      <h2>Connectez-vous à votre espace</h2>
      <p class="muted">Accédez à votre espace de recrutement.</p>
      <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
        @if (error()) { <div class="form-error" role="alert">{{ error() }}</div> }
        <mat-form-field>
          <mat-label>Adresse e-mail</mat-label>
          <mat-icon matPrefix>mail_outline</mat-icon>
          <input matInput type="email" formControlName="email" autocomplete="username">
          @if (form.controls.email.touched && form.controls.email.invalid) { <mat-error>Saisissez une adresse e-mail valide.</mat-error> }
        </mat-form-field>
        <mat-form-field>
          <mat-label>Mot de passe</mat-label>
          <mat-icon matPrefix>lock_outline</mat-icon>
          <input matInput [type]="hide() ? 'password' : 'text'" formControlName="password" autocomplete="current-password">
          <button mat-icon-button matSuffix type="button" (click)="hide.set(!hide())" [attr.aria-label]="hide() ? 'Afficher le mot de passe' : 'Masquer le mot de passe'">
            <mat-icon>{{ hide() ? 'visibility' : 'visibility_off' }}</mat-icon>
          </button>
          @if (form.controls.password.touched && form.controls.password.invalid) { <mat-error>Le mot de passe est requis.</mat-error> }
        </mat-form-field>
        <button mat-flat-button color="primary" class="full cta" [disabled]="loading()">
          @if (loading()) { <mat-spinner diameter="20" /> } @else { Se connecter }
        </button>
      </form>
      <p class="muted" style="margin-top:22px">Pas encore de compte ? <a routerLink="/register">Créer un compte candidat</a></p>
    </app-auth-layout>`
})
export class LoginComponent {
  private fb = inject(NonNullableFormBuilder);
  private auth = inject(AuthService);
  private router = inject(Router);

  form = this.fb.group({ email: ['', [Validators.required, Validators.email]], password: ['', Validators.required] });
  loading = signal(false);
  error = signal('');
  hide = signal(true);

  submit(): void {
    if (this.form.invalid) { this.form.markAllAsTouched(); return; }
    this.loading.set(true);
    this.error.set('');
    this.auth.login(this.form.getRawValue()).subscribe({
      next: () => this.router.navigateByUrl('/dashboard'),
      error: e => { this.error.set(e.error?.message ?? 'Connexion impossible. Vérifiez votre réseau.'); this.loading.set(false); }
    });
  }
}
