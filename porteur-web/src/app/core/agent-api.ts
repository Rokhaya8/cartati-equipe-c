import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import { Account, Card } from './bank-api';

export interface Customer {
  id: string;
  phoneNumber: string;
  firstName: string;
  lastName: string;
  status: string;
}

export interface NewCustomer {
  phoneNumber: string;
  firstName: string;
  lastName: string;
  nationalId: string;
}

/** Fichier de compensation reçu du switch, avec les écarts trouvés par la banque. */
export interface ClearingFile {
  fileId: string;
  clearingDate: string;
  status: 'A_IMPORTER' | 'IMPORTE' | 'REJETE';
  rejectionReason?: string;
  lineCount?: number;
  capturesTotal?: number;
  refundsTotal?: number;
  comparedAt?: string;
  gaps: {
    operationId: string;
    transactionId: string;
    type: 'ABSENTE_EMETTEUR' | 'ABSENTE_SWITCH' | 'MONTANT_DIFFERENT' | 'STATUT_DIFFERENT';
    switchAmount?: number;
    issuerAmount?: number;
  }[];
}

/** Actions de l'agent. Le serveur vérifie le rôle AGENT à chaque appel. */
@Injectable({ providedIn: 'root' })
export class AgentApi {
  private readonly http = inject(HttpClient);

  /** Le numéro part dans le corps : une adresse finirait dans l'historique et les journaux. */
  search(phoneNumber: string): Promise<Customer> {
    return firstValueFrom(this.http.post<Customer>('/api/users/search', { phoneNumber }));
  }

  create(customer: NewCustomer): Promise<{ user: Customer; temporaryPassword: string }> {
    return firstValueFrom(
      this.http.post<{ user: Customer; temporaryPassword: string }>('/api/users', { ...customer, role: 'CLIENT' }),
    );
  }

  accounts(ownerId: string): Promise<Account[]> {
    return firstValueFrom(this.http.get<Account[]>('/api/issuer/agent/accounts', { params: { ownerId } }));
  }

  cards(ownerId: string): Promise<Card[]> {
    return firstValueFrom(this.http.get<Card[]>('/api/issuer/agent/cards', { params: { ownerId } }));
  }

  openAccount(ownerId: string, initialDeposit: number): Promise<Account> {
    return firstValueFrom(this.http.post<Account>('/api/issuer/agent/accounts', { ownerId, initialDeposit }));
  }

  issueCard(accountId: string): Promise<Card> {
    return firstValueFrom(this.http.post<Card>('/api/issuer/agent/cards', { accountId }));
  }

  issuePrepaid(ownerId: string, identityVerified: boolean): Promise<Card> {
    return firstValueFrom(this.http.post<Card>('/api/issuer/agent/prepaid-cards', { ownerId, identityVerified }));
  }

  /** Espèces déposées au guichet. */
  topUp(cardId: string, topUpId: string, amount: number): Promise<Card> {
    return firstValueFrom(
      this.http.post<Card>(`/api/issuer/agent/prepaid-cards/${cardId}/top-ups`, { topUpId, amount }),
    );
  }

  verifyIdentity(cardId: string): Promise<Card> {
    return firstValueFrom(this.http.post<Card>(`/api/issuer/agent/prepaid-cards/${cardId}/verify`, null));
  }

  oppose(cardId: string): Promise<Card> {
    return firstValueFrom(this.http.post<Card>(`/api/issuer/agent/cards/${cardId}/oppose`, null));
  }

  clearingFiles(): Promise<ClearingFile[]> {
    return firstValueFrom(this.http.get<ClearingFile[]>('/api/issuer/agent/clearing-files'));
  }

  compareClearingFile(fileId: string): Promise<void> {
    return firstValueFrom(this.http.post<void>(`/api/issuer/agent/clearing-files/${fileId}/compare`, null));
  }

  searchClearingFiles(clearingDate: string): Promise<{ newFiles: number }> {
    return firstValueFrom(
      this.http.post<{ newFiles: number }>('/api/issuer/agent/clearing-files/search', null, {
        params: { clearingDate },
      }),
    );
  }
}
