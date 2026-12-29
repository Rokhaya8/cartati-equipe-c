import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';

import { HOME_BY_ROLE } from './login.config';
import { SessionStore } from './session';

/** Confort seulement : c'est le serveur qui refuse les données à un mauvais rôle. */
export const roleGuard =
  (role: string): CanActivateFn =>
  (_route, state) => {
    const session = inject(SessionStore);
    const router = inject(Router);
    if (session.token() === null) {
      return router.createUrlTree(['/connexion'], { queryParams: { suite: state.url } });
    }
    return session.role() === role || router.parseUrl(HOME_BY_ROLE[session.role()!] ?? '/connexion');
  };
