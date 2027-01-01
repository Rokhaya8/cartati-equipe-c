import { Component, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';

import { Account, BankApi, Card } from './bank-api';
import { parseCents } from './money';
import { errorMessage } from './problem';

/** Création d'une carte virtuelle temporaire. */
@Component({
  selector: 'app-virtual-card-form',
  imports: [ReactiveFormsModule],
  template: `
    @if (!opened()) {
      <button (click)="opened.set(true)">Créer une carte virtuelle</button>
    } @else {
      <form class="panel" [formGroup]="form" (ngSubmit)="create()">
        <h3>Nouvelle carte virtuelle</h3>
        <p class="muted small">
          Un numéro temporaire pour acheter sur internet sans donner celui de votre vraie carte. L’argent sort de votre
          compte.
        </p>
        @if (accounts().length > 1) {
          <label>
            Compte
            <select formControlName="accountId">
              @for (account of accounts(); track account.id) {
                <option [value]="account.id">…{{ account.accountNumber.slice(-6) }}</option>
              }
            </select>
          </label>
        }
        <div class="two">
          <label>Montant maximum (DH) <input formControlName="maxAmount" inputmode="decimal" placeholder="300,00" /></label>
          <label>
            Durée
            <select formControlName="validityHours">
              @for (hours of durations; track hours) {
                <option [ngValue]="hours">{{ hours }} h</option>
              }
            </select>
          </label>
        </div>
        <label class="check"><input type="checkbox" formControlName="singleUse" /> Un seul paiement, puis elle s’arrête</label>
        <label class="check">
          <input type="checkbox" formControlName="singleMerchant" /> Un seul commerçant : le premier que je paie
        </label>
        @if (error()) {
          <p class="message bad" role="alert">{{ error() }}</p>
        }
        <div class="actions">
          <button class="primary" [disabled]="busy()">Créer la carte</button>
          <button type="button" (click)="opened.set(false)">Annuler</button>
        </div>
      </form>
    }
  `,
})
export class VirtualCardForm {
  private readonly api = inject(BankApi);

  readonly accounts = input.required<Account[]>();
  readonly created = output<Card>();

  protected readonly durations = [1, 2, 4, 8, 12, 24];
  protected readonly opened = signal(false);
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly form = new FormGroup({
    accountId: new FormControl('', { nonNullable: true }),
    maxAmount: new FormControl('', { nonNullable: true, validators: Validators.required }),
    validityHours: new FormControl(2, { nonNullable: true }),
    singleUse: new FormControl(true, { nonNullable: true }),
    singleMerchant: new FormControl(false, { nonNullable: true }),
  });

  protected async create(): Promise<void> {
    const { accountId, maxAmount, ...rules } = this.form.getRawValue();
    const cents = parseCents(maxAmount);
    if (cents === null || cents < 100) {
      this.error.set('Écrivez un montant d’au moins 1 DH, comme 300 ou 99,90.');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    try {
      const account = accountId || this.accounts()[0].id;
      this.created.emit(await this.api.createVirtual({ accountId: account, maxAmount: cents, ...rules }));
      this.form.reset();
      this.opened.set(false);
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }
}
