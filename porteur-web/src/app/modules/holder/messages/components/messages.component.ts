import { DatePipe } from '@angular/common';
import { Component, DestroyRef, inject, signal } from '@angular/core';

import { BankApi, Sms } from '../../../../core/bank-api';
import { errorMessage } from '../../../../core/problem';

@Component({
  selector: 'app-messages',
  imports: [DatePipe],
  templateUrl: './messages.component.html',
})
export class MessagesPage {
  private readonly api = inject(BankApi);

  protected readonly messages = signal<Sms[]>([]);
  protected readonly error = signal('');

  constructor() {
    void this.load();
    const timer = setInterval(() => void this.load(), 3000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  private async load(): Promise<void> {
    try {
      this.messages.set(await this.api.messages());
      this.error.set('');
    } catch (error) {
      this.error.set(errorMessage(error));
    }
  }
}
