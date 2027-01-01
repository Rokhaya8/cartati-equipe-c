import { Routes } from '@angular/router';

import { roleGuard } from './core/auth.guard';

export const routes: Routes = [
  { path: '', pathMatch: 'full', loadComponent: () => import('./modules/holder/accounts/components/accounts.component').then(m => m.AccountsPage), canActivate: [roleGuard('CLIENT')] },
  { path: 'messages', loadComponent: () => import('./modules/holder/messages/components/messages.component').then(m => m.MessagesPage), canActivate: [roleGuard('CLIENT')] },
  { path: 'agent', loadComponent: () => import('./modules/agent/agent/components/agent.component').then(m => m.AgentPage), canActivate: [roleGuard('AGENT')] },
  { path: 'agent/rapprochement', loadComponent: () => import('./modules/agent/clearing/components/clearing.component').then(m => m.ClearingPage), canActivate: [roleGuard('AGENT')] },
  // Publique : le client arrive ici depuis la boutique, sans être connecté à sa banque.
  { path: 'otp/:authenticationId', loadComponent: () => import('./modules/payment/otp/components/otp.component').then(m => m.OtpPage) },
  { path: 'connexion', loadComponent: () => import('./modules/auth/login/components/login.component').then(m => m.LoginPage) },
  { path: '**', redirectTo: '' },
];
