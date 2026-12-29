import { Injectable, computed, signal } from '@angular/core';

export interface Session {
  token: string;
  role: string;
  expiresAt: number;
}

const KEY = 'session';

/**
 * Garde le jeton dans sessionStorage : il disparaît à la fermeture de l'onglet.
 * Cacher un écran ne protège rien : c'est le serveur qui vérifie le jeton à chaque appel.
 */
@Injectable({ providedIn: 'root' })
export class SessionStore {
  private readonly current = signal<Session | null>(this.read());

  readonly connected = computed(() => this.current() !== null);
  readonly role = computed(() => this.current()?.role ?? null);

  token(): string | null {
    const session = this.current();
    if (session && session.expiresAt <= Date.now()) {
      this.close();
      return null;
    }
    return session?.token ?? null;
  }

  open(token: string, role: string, expiresIn: number): void {
    const session = { token, role, expiresAt: Date.now() + expiresIn * 1000 };
    sessionStorage.setItem(KEY, JSON.stringify(session));
    this.current.set(session);
  }

  close(): void {
    sessionStorage.removeItem(KEY);
    this.current.set(null);
  }

  private read(): Session | null {
    try {
      const session = JSON.parse(sessionStorage.getItem(KEY) ?? 'null') as Session | null;
      return session && session.expiresAt > Date.now() ? session : null;
    } catch {
      return null;
    }
  }
}
