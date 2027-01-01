import { Component, computed, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';

import { BankApi, Card } from './bank-api';
import { DhPipe, centsToText, parseCents } from './money';
import { errorMessage } from './problem';

/** Blocage, opposition et plafonds d'une carte. */
@Component({
  selector: 'app-card-settings',
  imports: [DhPipe, ReactiveFormsModule],
  template: `
    @let c = card();
    @if (c.type !== 'VIRTUELLE') {
      <p class="muted small">Plafonds : {{ c.dailyLimit | dh }} par jour, {{ c.monthlyLimit | dh }} par mois.</p>
    }
    @if (error()) {
      <p class="message bad" role="alert">{{ error() }}</p>
    }

    @switch (panel()) {
      @case ('limits') {
        <form class="panel" [formGroup]="limits" (ngSubmit)="saveLimits()">
          <div class="two">
            <label>Par jour (DH) <input formControlName="daily" inputmode="decimal" /></label>
            <label>Par mois (DH) <input formControlName="monthly" inputmode="decimal" /></label>
          </div>
          <div class="actions">
            <button class="primary" [disabled]="busy()">Enregistrer</button>
            <button type="button" (click)="panel.set('')">Annuler</button>
          </div>
        </form>
      }
      @case ('oppose') {
        <div class="panel">
          <p>
            <strong>Carte perdue ou volée ?</strong> L’opposition est définitive : cette carte ne marchera plus jamais.
          </p>
          <div class="actions">
            <button class="danger" (click)="change('oppose')" [disabled]="busy()">Faire opposition</button>
            <button (click)="panel.set('')">Annuler</button>
          </div>
        </div>
      }
      @default {
        @if (!opposed()) {
          <div class="actions">
            @if (c.status === 'ACTIVE') {
              <button (click)="change('block')" [disabled]="busy()">Bloquer</button>
            } @else {
              <button (click)="change('unblock')" [disabled]="busy()">Débloquer</button>
            }
            @if (c.type === 'VIRTUELLE') {
              <button class="danger" (click)="remove()" [disabled]="busy()">Supprimer</button>
            } @else {
              <button (click)="openLimits()">Changer les plafonds</button>
              <button class="danger" (click)="panel.set('oppose')">Carte perdue</button>
            }
          </div>
        }
      }
    }
  `,
})
export class CardSettings {
  private readonly api = inject(BankApi);

  readonly card = input.required<Card>();
  readonly changed = output<Card>();

  protected readonly opposed = computed(() => this.card().status === 'OPPOSEE');
  protected readonly panel = signal<'' | 'limits' | 'oppose'>('');
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly limits = new FormGroup({
    daily: new FormControl('', { nonNullable: true, validators: Validators.required }),
    monthly: new FormControl('', { nonNullable: true, validators: Validators.required }),
  });

  protected openLimits(): void {
    this.limits.setValue({
      daily: centsToText(this.card().dailyLimit),
      monthly: centsToText(this.card().monthlyLimit),
    });
    this.error.set('');
    this.panel.set('limits');
  }

  protected async saveLimits(): Promise<void> {
    const daily = parseCents(this.limits.controls.daily.value);
    const monthly = parseCents(this.limits.controls.monthly.value);
    if (daily === null || monthly === null) {
      this.error.set('Écrivez des montants comme 2000 ou 1500,50.');
      return;
    }
    await this.run(() => this.api.changeLimits(this.card().id, daily, monthly));
  }

  protected change(action: 'block' | 'unblock' | 'oppose'): Promise<void> {
    return this.run(() => this.api.changeCard(this.card().id, action));
  }

  protected remove(): Promise<void> {
    return this.run(() => this.api.closeVirtual(this.card().id));
  }

  private async run(call: () => Promise<Card>): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      this.changed.emit(await call());
      this.panel.set('');
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }
}
