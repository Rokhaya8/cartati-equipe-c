import { Pipe, PipeTransform } from '@angular/core';

/**
 * Affiche des centimes : 19990 devient « 199,90 DH ».
 * Le calcul reste sur des entiers : 0.1 + 0.2 ne vaut pas exactement 0.3 en JavaScript.
 */
@Pipe({ name: 'dh' })
export class DhPipe implements PipeTransform {
  transform(cents: number): string {
    const sign = cents < 0 ? '-' : '';
    const value = Math.abs(cents);
    const units = Math.trunc(value / 100)
      .toString()
      .replace(/\B(?=(\d{3})+(?!\d))/g, '\u202f');
    return `${sign}${units},${(value % 100).toString().padStart(2, '0')}\u00a0DH`;
  }
}

/** 19990 devient « 199,90 », pour préremplir un champ. */
export function centsToText(cents: number): string {
  return `${Math.trunc(cents / 100)},${(cents % 100).toString().padStart(2, '0')}`;
}

/** « 199,90 » devient 19990. Renvoie null si le texte n'est pas un montant valide. */
export function parseCents(text: string): number | null {
  const match = /^(\d{1,7})(?:[.,](\d{1,2}))?$/.exec(text.replace(/\s/g, ''));
  if (!match) {
    return null;
  }
  const cents = Number(match[1]) * 100 + Number((match[2] ?? '').padEnd(2, '0'));
  return cents > 0 ? cents : null;
}
