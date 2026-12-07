import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { Router } from '@angular/router';
import { tap } from 'rxjs';
import { AuthResponse, Role, User } from '../models';

const ACCESS = 'sr_access';
const REFRESH = 'sr_refresh';
const USER = 'sr_user';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private router = inject(Router);

  readonly user = signal<User | null>(this.readUser());
  readonly isLoggedIn = computed(() => !!this.user());
  readonly role = computed<Role | null>(() => this.user()?.role ?? null);
  readonly isStaff = computed(() => this.role() === 'ADMIN' || this.role() === 'RECRUITER');

  get accessToken(): string | null { return localStorage.getItem(ACCESS); }
  get hasRefreshToken(): boolean { return !!localStorage.getItem(REFRESH); }

  login(body: { email: string; password: string }) {
    return this.http.post<AuthResponse>('/api/auth/login', body).pipe(tap(r => this.store(r)));
  }

  register(body: { fullName: string; email: string; password: string }) {
    return this.http.post<AuthResponse>('/api/auth/register', body).pipe(tap(r => this.store(r)));
  }

  refresh() {
    return this.http
      .post<AuthResponse>('/api/auth/refresh', { refreshToken: localStorage.getItem(REFRESH) })
      .pipe(tap(r => this.store(r)));
  }

  logout(): void {
    localStorage.removeItem(ACCESS);
    localStorage.removeItem(REFRESH);
    localStorage.removeItem(USER);
    this.user.set(null);
    this.router.navigateByUrl('/login');
  }

  private store(r: AuthResponse): void {
    localStorage.setItem(ACCESS, r.accessToken);
    localStorage.setItem(REFRESH, r.refreshToken);
    localStorage.setItem(USER, JSON.stringify(r.user));
    this.user.set(r.user);
  }

  private readUser(): User | null {
    try { return JSON.parse(localStorage.getItem(USER) ?? 'null'); } catch { return null; }
  }
}
