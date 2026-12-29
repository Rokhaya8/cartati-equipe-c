import { HttpClient } from '@angular/common/http';
import { Component, inject, input, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';

import { errorMessage } from '../../../../core/problem';
import { SessionStore } from '../../../../core/session';
import { HOME_BY_ROLE, LOGIN_TITLE } from '../../../../core/login.config';

interface LoginResponse {
  role: string;
  passwordChangeRequired: boolean;
  accessToken: string;
  expiresIn: number;
}

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule],
  templateUrl: './login.component.html',
})
export class LoginPage {
  private readonly http = inject(HttpClient);
  private readonly session = inject(SessionStore);
  private readonly router = inject(Router);
  private readonly forms = inject(FormBuilder).nonNullable;

  /** Page demandée avant la connexion. */
  readonly suite = input<string>();

  protected readonly title = LOGIN_TITLE;
  protected readonly busy = signal(false);
  protected readonly error = signal('');
  protected readonly temporary = signal<string | null>(null);

  protected readonly login = this.forms.group({
    phoneNumber: ['', [Validators.required, Validators.pattern(/^0[5-7]\d{8}$/)]],
    password: ['', Validators.required],
  });
  protected readonly change = this.forms.group({
    newPassword: ['', [Validators.required, Validators.pattern(/^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).{10,64}$/)]],
  });

  protected connect(): Promise<void> {
    return this.run(async () => {
      const response = await firstValueFrom(
        this.http.post<LoginResponse>('/api/auth/login', this.login.getRawValue()),
      );
      if (!(response.role in HOME_BY_ROLE)) {
        this.error.set('Ce compte ne donne pas accès à cette application.');
      } else if (response.passwordChangeRequired) {
        this.temporary.set(response.accessToken);
      } else {
        this.session.open(response.accessToken, response.role, response.expiresIn);
        // Chemin interne seulement : une adresse externe permettrait de piéger l'utilisateur.
        const next = this.suite();
        await this.router.navigateByUrl(next && /^\/(?!\/)/.test(next) ? next : HOME_BY_ROLE[response.role]);
      }
    });
  }

  protected changePassword(): Promise<void> {
    return this.run(async () => {
      const newPassword = this.change.getRawValue().newPassword;
      await firstValueFrom(
        this.http.post(
          '/api/auth/change-password',
          { currentPassword: this.login.getRawValue().password, newPassword },
          { headers: { Authorization: `Bearer ${this.temporary()}` } },
        ),
      );
      this.login.patchValue({ password: newPassword });
      this.temporary.set(null);
      await this.connect();
    });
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
