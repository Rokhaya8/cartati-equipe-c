import { Component, computed, input } from '@angular/core';

import { Card } from '../core/bank-api';

const CARD_LABELS = {
  CLASSIQUE: 'Classique',
  PREPAYEE: 'Prépayée',
  VIRTUELLE: 'Virtuelle',
};

@Component({
  selector: 'app-payment-card',
  host: { class: 'payment-card-host' },
  template: `
    <div class="payment-card" [attr.data-type]="card().type" [class.card-inactive]="card().status !== 'ACTIVE'">
      <div class="payment-card-top"><strong>cartati<span>.</span></strong><span>{{ label() }}</span></div>
      <span class="payment-card-chip" aria-hidden="true"></span>
      <div class="payment-card-number" [attr.aria-label]="'Carte se terminant par ' + lastFour()">
        <span aria-hidden="true">•••• &nbsp;•••• &nbsp;•••• &nbsp;{{ lastFour() }}</span>
      </div>
      <div class="payment-card-bottom">
        <span><small>EXPIRATION</small>{{ expiry() }}</span>
        <span class="payment-card-mark" aria-hidden="true"></span>
      </div>
    </div>
  `,
})
export class PaymentCard {
  readonly card = input.required<Card>();
  protected readonly label = computed(() => CARD_LABELS[this.card().type]);
  protected readonly lastFour = computed(() => this.card().maskedPan.slice(-4));
  protected readonly expiry = computed(() => {
    const [year, month] = this.card().expiry.split('-');
    return `${month}/${year.slice(-2)}`;
  });
}
