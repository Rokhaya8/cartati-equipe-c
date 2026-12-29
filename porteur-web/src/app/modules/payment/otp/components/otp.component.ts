import { Component, DestroyRef, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';

import { BankApi, OtpView } from '../../../../core/bank-api';
import { SHOP_PAYMENT_URL } from '../../../../core/config';
import { DhPipe } from '../../../../core/money';
import { errorMessage } from '../../../../core/problem';

@Component({
  selector: 'app-otp',
  imports: [ReactiveFormsModule, DhPipe],
  templateUrl: './otp.component.html',
})
export class OtpPage implements OnInit {
  private readonly api = inject(BankApi);

  readonly authenticationId = input.required<string>();
  protected readonly view = signal<OtpView | null>(null);
  protected readonly error = signal('');
  protected readonly wrong = signal(false);
  protected readonly busy = signal(false);
  protected readonly code = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, Validators.pattern(/^\d{6}$/)],
  });
  protected readonly form = new FormGroup({ code: this.code });

  private readonly now = signal(Date.now());
  protected readonly secondsLeft = computed(() => {
    const expiresAt = this.view()?.expiresAt;
    return expiresAt ? Math.max(0, Math.ceil((Date.parse(expiresAt) - this.now()) / 1000)) : 0;
  });
  protected readonly remaining = computed(() => {
    const seconds = this.secondsLeft();
    return `${Math.trunc(seconds / 60)} min ${(seconds % 60).toString().padStart(2, '0')} s`;
  });

  constructor() {
    const timer = setInterval(() => this.now.set(Date.now()), 1000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
  }

  async ngOnInit(): Promise<void> {
    try {
      this.view.set(await this.api.otp(this.authenticationId()));
    } catch (error) {
      this.error.set(errorMessage(error));
    }
  }

  protected async submit(): Promise<void> {
    if (this.code.invalid || this.busy()) {
      this.error.set(this.code.invalid ? 'Le code contient 6 chiffres.' : '');
      return;
    }
    this.busy.set(true);
    this.error.set('');
    this.wrong.set(false);
    try {
      const view = await this.api.submitOtp(this.authenticationId(), this.code.value);
      this.view.set(view);
      this.code.reset();
      if (view.status === 'VALIDEE') {
        setTimeout(() => window.location.assign(this.returnUrl(view)), 1200);
      } else {
        this.wrong.set(view.status === 'EN_ATTENTE');
      }
    } catch (error) {
      this.error.set(errorMessage(error));
    } finally {
      this.busy.set(false);
    }
  }

  protected returnUrl(view: OtpView): string {
    return `${SHOP_PAYMENT_URL}${view.transactionId}?retour=1`;
  }
}
