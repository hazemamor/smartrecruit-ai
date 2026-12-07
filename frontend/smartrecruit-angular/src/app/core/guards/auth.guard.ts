import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { Role } from '../models';
import { AuthService } from '../services/auth.service';

/** Améliore l'expérience : la vraie protection reste appliquée côté serveur. */
export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return auth.isLoggedIn() || inject(Router).createUrlTree(['/login']);
};

export const guestGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  return !auth.isLoggedIn() || inject(Router).createUrlTree(['/dashboard']);
};

export const roleGuard = (...roles: Role[]): CanActivateFn => () => {
  const role = inject(AuthService).role();
  return (role !== null && roles.includes(role)) || inject(Router).createUrlTree(['/dashboard']);
};
