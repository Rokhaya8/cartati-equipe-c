import { Routes } from '@angular/router';

import { roleGuard } from './core/auth.guard';

export const routes: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'messages' },
  { path: 'messages', loadComponent: () => import('./modules/holder/messages/components/messages.component').then(m => m.MessagesPage), canActivate: [roleGuard('CLIENT')] },
  // Publique : le client arrive ici depuis la boutique, sans être connecté à sa banque.
  { path: 'otp/:authenticationId', loadComponent: () => import('./modules/payment/otp/components/otp.component').then(m => m.OtpPage) },
  { path: 'connexion', loadComponent: () => import('./modules/auth/login/components/login.component').then(m => m.LoginPage) },
  { path: '**', redirectTo: '' },
];
