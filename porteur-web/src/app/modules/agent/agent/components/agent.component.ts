import { NgTemplateOutlet } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, FormControl, ReactiveFormsModule, Validators } from '@angular/forms';

import { AgentApi, Customer } from '../../../../core/agent-api';
import { Account, Card } from '../../../../core/bank-api';
import { DhPipe, parseCents } from '../../../../core/money';
import { errorMessage } from '../../../../core/problem';

const PHONE = /^0[5-7]\d{8}$/;
const CARD_STATUSES = { ACTIVE: 'Active', BLOQUEE: 'Bloquée', OPPOSEE: 'En opposition', CLOTUREE: 'Clôturée' };

/** Guichet de la banque : trouver ou créer un client, ouvrir un compte, émettre une carte. */
@Component({
  selector: 'app-agent',
  imports: [DhPipe, NgTemplateOutlet, ReactiveFormsModule],
  templateUrl: './agent.component.html',
})
export class AgentPage {
  private readonly api = inject(AgentApi);
  private readonly forms = inject(FormBuilder).nonNullable;

  protected readonly customer = signal<Customer | null>(null);
  protected readonly accounts = signal<Account[]>([]);
  protected readonly cards = signal<Card[]>([]);
  protected readonly prepaidCards = computed(() => this.cards().filter((card) => card.type === 'PREPAYEE'));
  /** Recharge en cours de saisie. Son identifiant ne change pas si on réessaie. */
  protected readonly loading = signal<{ id: string; topUpId: string } | null>(null);
  protected readonly temporaryPassword = signal('');
  protected readonly opposing = signal('');
  protected readonly error = signal('');
  protected readonly busy = signal(false);

  protected readonly search = this.forms.group({
    phoneNumber: ['', [Validators.required, Validators.pattern(PHONE)]],
  });
  protected readonly creation = this.forms.group({
    firstName: ['', Validators.required],
    lastName: ['', Validators.required],
    phoneNumber: ['', [Validators.required, Validators.pattern(PHONE)]],
    nationalId: ['', Validators.required],
  });
  protected readonly opening = this.forms.group({ deposit: new FormControl('', { nonNullable: true }) });
  protected readonly prepaid = this.forms.group({ identityVerified: false });
  protected readonly cash = this.forms.group({ amount: '' });

  protected find(): Promise<void> {
    return this.run(async () => this.open(await this.api.search(this.search.getRawValue().phoneNumber)));
  }

  protected create(): Promise<void> {
    return this.run(async () => {
      const created = await this.api.create(this.creation.getRawValue());
      await this.open(created.user);
      this.temporaryPassword.set(created.temporaryPassword);
      this.creation.reset();
    });
  }

  protected openAccount(customer: Customer): Promise<void> {
    return this.run(async () => {
      const deposit = parseCents(this.opening.getRawValue().deposit);
      if (deposit === null) {
        this.error.set('Écrivez un montant comme 1000 ou 1500,50.');
        return;
      }
      const account = await this.api.openAccount(customer.id, deposit);
      this.accounts.update((all) => [...all, account]);
      this.opening.reset();
    });
  }

  protected issueCard(account: Account): Promise<void> {
    return this.run(async () => {
      const card = await this.api.issueCard(account.id);
      this.cards.update((all) => [...all, card]);
    });
  }

  protected issuePrepaid(customer: Customer): Promise<void> {
    return this.run(async () => {
      const card = await this.api.issuePrepaid(customer.id, this.prepaid.getRawValue().identityVerified);
      this.cards.update((all) => [...all, card]);
      this.prepaid.reset();
    });
  }

  protected openCash(card: Card): void {
    this.cash.reset();
    this.loading.set({ id: card.id, topUpId: crypto.randomUUID() });
  }

  protected topUp(card: Card): Promise<void> {
    return this.run(async () => {
      const amount = parseCents(this.cash.getRawValue().amount);
      if (amount === null || amount < 100) {
        this.error.set('Écrivez un montant d’au moins 1 DH, comme 200 ou 150,50.');
        return;
      }
      this.replace(await this.api.topUp(card.id, this.loading()!.topUpId, amount));
      this.loading.set(null);
    });
  }

  protected verify(card: Card): Promise<void> {
    return this.run(async () => this.replace(await this.api.verifyIdentity(card.id)));
  }

  protected oppose(card: Card): Promise<void> {
    return this.run(async () => {
      this.replace(await this.api.oppose(card.id));
      this.opposing.set('');
    });
  }

  protected cardsOf(account: Account): Card[] {
    return this.cards().filter((card) => card.accountId === account.id && !card.virtual?.finished);
  }

  protected cardStatus(card: Card): string {
    return CARD_STATUSES[card.status];
  }

  private replace(changed: Card): void {
    this.cards.update((all) => all.map((one) => (one.id === changed.id ? changed : one)));
  }

  private async open(customer: Customer): Promise<void> {
    const [accounts, cards] = await Promise.all([this.api.accounts(customer.id), this.api.cards(customer.id)]);
    this.temporaryPassword.set('');
    this.opposing.set('');
    this.loading.set(null);
    this.customer.set(customer);
    this.accounts.set(accounts);
    this.cards.set(cards);
  }

  private async run(action: () => Promise<void>): Promise<void> {
    this.busy.set(true);
    this.error.set('');
    try {
      await action();
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }
}
