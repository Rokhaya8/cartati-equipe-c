import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';

import { IonApp, IonIcon } from '@ionic/angular/standalone';
import { chatbubbleEllipsesOutline, gridOutline, layersOutline, logOutOutline, peopleOutline, walletOutline } from 'ionicons/icons';

import { SessionStore } from './core/session';

@Component({
  selector: 'app-root',
  imports: [IonApp, IonIcon, RouterOutlet, RouterLink, RouterLinkActive],
  template: `
    <ion-app class="cartati-shell" [class.with-rail]="session.connected()">
      @if (session.connected()) {
        <aside class="app-rail">
          <a class="rail-brand" routerLink="/" aria-label="CARTATI, accueil">
            <span class="brand-mark" aria-hidden="true">C.</span><span>cartati<span class="brand-dot">.</span></span>
          </a>
          <nav aria-label="Espace bancaire">
            @if (session.role() === 'CLIENT') {
              <a routerLink="/" routerLinkActive="on" ariaCurrentWhenActive="page" [routerLinkActiveOptions]="{ exact: true }">
                <ion-icon [icon]="icons.overview" aria-hidden="true" />Comptes
              </a>
              <a routerLink="/messages" routerLinkActive="on" ariaCurrentWhenActive="page">
                <ion-icon [icon]="icons.messages" aria-hidden="true" />Messages
              </a>
            } @else {
              <a routerLink="/agent" routerLinkActive="on" ariaCurrentWhenActive="page" [routerLinkActiveOptions]="{ exact: true }">
                <ion-icon [icon]="icons.people" aria-hidden="true" />Clients
              </a>
              <a routerLink="/agent/rapprochement" routerLinkActive="on" ariaCurrentWhenActive="page">
                <ion-icon [icon]="icons.clearing" aria-hidden="true" />Rapprochement
              </a>
            }
          </nav>
          <button class="rail-logout" (click)="logout()">
            <ion-icon [icon]="icons.logout" aria-hidden="true" />Se déconnecter
          </button>
        </aside>
      } @else {
        <header class="public-head">
          <a class="rail-brand" routerLink="/"><span class="brand-mark" aria-hidden="true">C.</span><span>cartati.</span></a>
        </header>
      }
      <main><router-outlet /></main>
    </ion-app>
  `,
})
export class App {
  protected readonly session = inject(SessionStore);
  private readonly router = inject(Router);
  protected readonly icons = {
    overview: gridOutline,
    wallet: walletOutline,
    messages: chatbubbleEllipsesOutline,
    people: peopleOutline,
    clearing: layersOutline,
    logout: logOutOutline,
  };

  protected logout(): void {
    this.session.close();
    void this.router.navigate(['/connexion']);
  }
}
