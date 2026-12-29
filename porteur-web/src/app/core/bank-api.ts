import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

export interface Account {
  id: string;
  accountNumber: string;
  holderName: string;
  balance: number;
  reserved: number;
  available: number;
}

export interface Card {
  accountId: string;
  id: string;
  type: 'CLASSIQUE' | 'PREPAYEE' | 'VIRTUELLE';
  maskedPan: string;
  expiry: string;
  status: 'ACTIVE' | 'BLOQUEE' | 'OPPOSEE' | 'CLOTUREE';
  dailyLimit: number;
  monthlyLimit: number;
  /** Fin du jeton de la carte dans un téléphone. Absent si elle n'est dans aucun téléphone. */
  walletToken?: string;
  /** Carte prépayée : son propre argent. */
  prepaid?: { level: 'ANONYME' | 'VERIFIEE'; balance: number; reserved: number; available: number; maxBalance: number };
  /** Carte virtuelle : finished veut dire qu'elle ne peut plus payer. */
  virtual?: {
    maxAmount: number;
    spent: number;
    expiresAt: string;
    singleUse: boolean;
    singleMerchant: boolean;
    finished: boolean;
  };
}

export interface NewVirtualCard {
  accountId: string;
  maxAmount: number;
  validityHours: number;
  singleUse: boolean;
  singleMerchant: boolean;
}

/** Recharge ou clôture d'une carte prépayée. */
export interface Transfer {
  id: string;
  type: 'RECHARGE' | 'CLOTURE';
  cardId: string;
  amount: number;
  cash: boolean;
  createdAt: string;
}

/** Reçue une seule fois, quand la carte est ajoutée au téléphone. */
export interface WalletKey {
  cardId: string;
  token: string;
  deviceKey: string;
}

export interface CardSecrets {
  pan: string;
  expiry: string;
  cvv: string;
}

export interface Operation {
  transactionId: string;
  merchantName: string;
  amount: number;
  channel: 'EN_LIGNE' | 'TERMINAL';
  status: string;
  /** Déjà rendu par le commerçant. */
  refundedTotal: number;
  refusalCode?: string;
  maskedPan?: string;
  decidedAt: string;
}

export interface OperationsPage {
  content: Operation[];
  page: { number: number; totalPages: number; totalElements: number };
}

export interface Sms {
  sentAt: string;
  text: string;
}

export interface OtpView {
  transactionId: string;
  merchantName: string;
  amount: number;
  maskedPan?: string;
  status: 'EN_ATTENTE' | 'VALIDEE' | 'ECHOUEE' | 'UTILISEE' | 'REFUSEE';
  remainingAttempts: number;
  expiresAt?: string;
}

/** Tous les montants sont en centimes. */
@Injectable({ providedIn: 'root' })
export class BankApi {
  private readonly http = inject(HttpClient);

  accounts(): Promise<Account[]> {
    return firstValueFrom(this.http.get<Account[]>('/api/issuer/me/accounts'));
  }

  cards(): Promise<Card[]> {
    return firstValueFrom(this.http.get<Card[]>('/api/issuer/me/cards'));
  }

  operations(page: number): Promise<OperationsPage> {
    return firstValueFrom(this.http.get<OperationsPage>('/api/issuer/me/operations', { params: { page } }));
  }

  reveal(cardId: string): Promise<CardSecrets> {
    return firstValueFrom(this.http.post<CardSecrets>(`/api/issuer/me/cards/${cardId}/reveal`, null));
  }

  /** block et unblock sont réversibles, oppose est définitif. */
  changeCard(cardId: string, action: 'block' | 'unblock' | 'oppose'): Promise<Card> {
    return firstValueFrom(this.http.post<Card>(`/api/issuer/me/cards/${cardId}/${action}`, null));
  }

  changeLimits(cardId: string, dailyLimit: number, monthlyLimit: number): Promise<Card> {
    return firstValueFrom(
      this.http.put<Card>(`/api/issuer/me/cards/${cardId}/limits`, { dailyLimit, monthlyLimit }),
    );
  }

  topUp(cardId: string, topUpId: string, accountId: string, amount: number): Promise<Card> {
    return firstValueFrom(
      this.http.post<Card>(`/api/issuer/me/prepaid-cards/${cardId}/top-ups`, { topUpId, accountId, amount }),
    );
  }

  closePrepaid(cardId: string, accountId: string): Promise<Card> {
    return firstValueFrom(this.http.post<Card>(`/api/issuer/me/prepaid-cards/${cardId}/close`, { accountId }));
  }

  transfers(): Promise<Transfer[]> {
    return firstValueFrom(this.http.get<Transfer[]>('/api/issuer/me/transfers'));
  }

  createVirtual(card: NewVirtualCard): Promise<Card> {
    return firstValueFrom(this.http.post<Card>('/api/issuer/me/virtual-cards', card));
  }

  closeVirtual(cardId: string): Promise<Card> {
    return firstValueFrom(this.http.post<Card>(`/api/issuer/me/virtual-cards/${cardId}/close`, null));
  }

  addToWallet(cardId: string): Promise<WalletKey> {
    return firstValueFrom(this.http.post<WalletKey>(`/api/issuer/me/cards/${cardId}/wallet`, null));
  }

  removeFromWallet(cardId: string): Promise<void> {
    return firstValueFrom(this.http.delete<void>(`/api/issuer/me/cards/${cardId}/wallet`));
  }

  messages(): Promise<Sms[]> {
    return firstValueFrom(this.http.get<Sms[]>('/api/issuer/me/sms'));
  }

  otp(id: string): Promise<OtpView> {
    return firstValueFrom(this.http.get<OtpView>(`/api/issuer/otp/${encodeURIComponent(id)}`));
  }

  submitOtp(id: string, code: string): Promise<OtpView> {
    return firstValueFrom(this.http.post<OtpView>(`/api/issuer/otp/${encodeURIComponent(id)}`, { code }));
  }
}
