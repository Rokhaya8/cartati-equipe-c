import { Component, inject, input, output, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';

import { Account, BankApi, Card } from './bank-api';
import { DhPipe, parseCents } from './money';
import { errorMessage } from './problem';

/** Recharge et clôture d'une carte prépayée. */
@Component({
  selector: 'app-prepaid-actions',
  imports: [DhPipe, ReactiveFormsModule],
  template: `
    @let p = card().prepaid!;
    <p class="muted small">
      Cette carte a son propre argent. Solde maximum : {{ p.maxBalance | dh }}
      {{ p.level === 'ANONYME' ? '(identité non vérifiée : passez à la banque pour monter à 20 000 DH).' : '(identité vérifiée).' }}
    </p>
    @if (error()) {
      <p class="message bad" role="alert">{{ error() }}</p>
    }
    @if (panel() === '') {
      <div class="actions">
        @if (card().status !== 'OPPOSEE') {
          <button (click)="open('topUp')">Recharger</button>
        }
        <button (click)="open('close')">Clôturer</button>
      </div>
    } @else {
      <form class="panel" [formGroup]="form" (ngSubmit)="panel() === 'topUp' ? topUp() : close()">
        @if (panel() === 'close') {
          <p>
            <strong>La clôture est définitive.</strong> Les {{ p.available | dh }} de la carte vont sur le compte choisi. Un
            remboursement arrivé plus tard ira aussi sur ce compte.
          </p>
        } @else {
          <label>Montant (DH) <input formControlName="amount" inputmode="decimal" placeholder="200,00" /></label>
        }
        <label>
          {{ panel() === 'topUp' ? 'Depuis le compte' : 'Rendre l’argent sur le compte' }}
          <select formControlName="accountId">
            @for (account of accounts(); track account.id) {
              <option [value]="account.id">…{{ account.accountNumber.slice(-6) }} ({{ account.available | dh }})</option>
            }
          </select>
        </label>
        @if (!accounts().length) {
          <small>Il faut un compte bancaire. Un agent de la banque peut en ouvrir un.</small>
        }
        <div class="actions">
          <button [class]="panel() === 'topUp' ? 'primary' : 'danger'" [disabled]="busy() || form.invalid">
            {{ panel() === 'topUp' ? 'Recharger' : 'Clôturer la carte' }}
          </button>
          <button type="button" (click)="panel.set('')">Annuler</button>
        </div>
      </form>
    }
  `,
})
export class PrepaidActions {
  private readonly api = inject(BankApi);

  readonly card = input.required<Card>();
  readonly accounts = input.required<Account[]>();
  /** L'argent a bougé : la page recharge aussi les soldes. */
  readonly moved = output<void>();

  protected readonly panel = signal<'' | 'topUp' | 'close'>('');
  protected readonly error = signal('');
  protected readonly busy = signal(false);
  protected readonly form = new FormGroup({
    amount: new FormControl('', { nonNullable: true }),
    accountId: new FormControl('', { nonNullable: true, validators: Validators.required }),
  });
  /** Gardé tant que le formulaire reste ouvert : réessayer après une coupure ne recharge pas deux fois. */
  private topUpId = '';

  protected open(panel: 'topUp' | 'close'): void {
    this.topUpId = crypto.randomUUID();
    this.form.setValue({ amount: '', accountId: this.accounts()[0]?.id ?? '' });
    this.error.set('');
    this.panel.set(panel);
  }

  protected topUp(): Promise<void> {
    const { amount, accountId } = this.form.getRawValue();
    const cents = parseCents(amount);
    if (cents === null || cents < 100) {
      this.error.set('Écrivez un montant d’au moins 1 DH, comme 200 ou 150,50.');
      return Promise.resolve();
    }
    return this.run(() => this.api.topUp(this.card().id, this.topUpId, accountId, cents));
  }

  protected close(): Promise<void> {
    return this.run(() => this.api.closePrepaid(this.card().id, this.form.getRawValue().accountId));
  }

  private async run(call: () => Promise<Card>): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await call();
      this.panel.set('');
      this.moved.emit();
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }
}
