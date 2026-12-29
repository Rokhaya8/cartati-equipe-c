import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';

import { SessionStore } from './session';

/** Le reste est public : connexion et page du code SMS. */
const PROTECTED = ['/api/issuer/me/', '/api/issuer/agent/', '/api/users'];

/** Ajoute le jeton aux appels protégés, et à eux seuls. */
export const authInterceptor: HttpInterceptorFn = (request, next) => {
  if (!PROTECTED.some((path) => request.url.startsWith(path))) {
    return next(request);
  }
  const session = inject(SessionStore);
  const router = inject(Router);
  const token = session.token();
  const sent = token ? request.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : request;
  return next(sent).pipe(
    catchError((error: HttpErrorResponse) => {
      if (error.status === 401) {
        session.close();
        void router.navigate(['/connexion'], { queryParams: { suite: router.url } });
      }
      return throwError(() => error);
    }),
  );
};
