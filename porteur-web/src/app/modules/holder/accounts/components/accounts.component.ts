import { DatePipe } from '@angular/common';
import { Component, DestroyRef, computed, inject, signal } from '@angular/core';

import { Account, BankApi, Card, CardSecrets, OperationsPage } from '../../../../core/bank-api';
import { CardSettings } from '../../../../core/card-settings';
import { DhPipe } from '../../../../core/money';
import { PrepaidActions } from '../../../../core/prepaid-actions';
import { errorMessage } from '../../../../core/problem';
import { VirtualCardForm } from '../../../../core/virtual-card-form';

import { PaymentCard } from '../../../../shared/payment-card.component';

const VISIBLE_MS = 30_000;

const STATUSES: Record<string, string> = {
  AUTORISEE: 'Réservé',
  CAPTUREE: 'Débité',
  REFUSEE: 'Refusé',
  ANNULEE: 'Annulé',
  REMBOURSEE: 'Remboursé',
};
const CARD_STATUSES = { ACTIVE: 'Active', BLOQUEE: 'Bloquée', OPPOSEE: 'En opposition', CLOTUREE: 'Clôturée' };

@Component({
  selector: 'app-accounts',
  imports: [CardSettings, DhPipe, DatePipe, PaymentCard, PrepaidActions, VirtualCardForm],
  templateUrl: './accounts.component.html',
})
export class AccountsPage {
  private readonly api = inject(BankApi);

  protected readonly accounts = signal<Account[]>([]);
  protected readonly cards = signal<Card[]>([]);
  /** Une carte virtuelle terminée ou une carte clôturée ne sert plus : elle passe dans une liste repliée. */
  protected readonly liveCards = computed(() => this.cards().filter((card) => !over(card)));
  protected readonly finishedCards = computed(() => this.cards().filter(over).reverse());
  protected readonly operations = signal<OperationsPage | null>(null);
  protected readonly secrets = signal<{ id: string; value: CardSecrets } | null>(null);
  protected readonly error = signal('');
  protected readonly loaded = signal(false);
  private timer?: ReturnType<typeof setTimeout>;

  constructor() {
    inject(DestroyRef).onDestroy(() => this.hide());
    void this.load();
  }

  protected async load(page = 0): Promise<void> {
    this.error.set('');
    try {
      const [accounts, cards, operations] = await Promise.all([
        this.api.accounts(),
        this.api.cards(),
        this.api.operations(page),
      ]);
      this.accounts.set(accounts);
      this.cards.set(cards);
      this.operations.set(operations);
      this.loaded.set(true);
    } catch (error) {
      this.error.set(errorMessage(error));
    }
  }

  /** Le numéro se masque tout seul après 30 secondes. */
  protected async reveal(card: Card): Promise<void> {
    try {
      this.secrets.set({ id: card.id, value: await this.api.reveal(card.id) });
      clearTimeout(this.timer);
      this.timer = setTimeout(() => this.hide(), VISIBLE_MS);
    } catch (error) {
      this.error.set(errorMessage(error));
    }
  }

  protected replace(changed: Card): void {
    this.cards.update((all) => all.map((card) => (card.id === changed.id ? changed : card)));
  }

  protected add(card: Card): void {
    this.cards.update((all) => [...all, card]);
  }

  protected hide(): void {
    clearTimeout(this.timer);
    this.secrets.set(null);
  }

  protected group(pan: string): string {
    return pan.replace(/(.{4})(?=.)/g, '$1 ');
  }

  protected month(expiry: string): string {
    return `${expiry.slice(5)}/${expiry.slice(2, 4)}`;
  }

  protected status(status: string): string {
    return STATUSES[status] ?? status;
  }

  protected cardStatus(card: Card): string {
    return CARD_STATUSES[card.status];
  }

  protected ended(card: Card): string {
    if (card.status !== 'ACTIVE' && card.status !== 'BLOQUEE') {
      return card.type === 'VIRTUELLE' ? 'Supprimée' : this.cardStatus(card);
    }
    return card.virtual?.singleUse && card.virtual.spent > 0 ? 'Utilisée' : 'Expirée';
  }
}

function over(card: Card): boolean {
  return card.status === 'CLOTUREE' || card.status === 'OPPOSEE' || !!card.virtual?.finished;
}
