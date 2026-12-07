import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, switchMap, throwError } from 'rxjs';
import { AuthService } from '../services/auth.service';

/** Ajoute le jeton JWT, et tente un renouvellement unique en cas de 401. */
export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const isAuthCall = req.url.includes('/api/auth/');
  const withToken = (token: string | null) =>
    token && !isAuthCall ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req;

  return next(withToken(auth.accessToken)).pipe(
    catchError((err: HttpErrorResponse) => {
      if (err.status !== 401 || isAuthCall) return throwError(() => err);
      if (!auth.hasRefreshToken) { auth.logout(); return throwError(() => err); }
      return auth.refresh().pipe(
        switchMap(() => next(withToken(auth.accessToken))),
        catchError(e => { auth.logout(); return throwError(() => e); })
      );
    })
  );
};
