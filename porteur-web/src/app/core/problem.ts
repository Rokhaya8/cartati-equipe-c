import { HttpErrorResponse } from '@angular/common/http';

const MESSAGES: Record<string, string> = {
  INVALID_CREDENTIALS: 'Numéro ou mot de passe incorrect.',
  ACCOUNT_BLOCKED: 'Ce compte est bloqué. Contactez votre banque.',
  INVALID_PASSWORD_CHANGE: 'Le nouveau mot de passe doit être différent de l’actuel.',
  PAYMENT_ALREADY_ACTIVE: 'Cette commande est déjà payée ou en cours de paiement.',
  SWITCH_UNAVAILABLE: 'Le switch ne répond pas. Réessayez plus tard.',
  FORBIDDEN_OPERATION: 'Vous n’avez pas accès à cette opération.',
  UNKNOWN_RESOURCE: 'Élément introuvable.',
  USER_NOT_FOUND: 'Aucun client avec ce numéro.',
  DUPLICATE_USER: 'Ce numéro de téléphone ou cette CIN existe déjà.',
  CARD_OPPOSED: 'Cette carte est en opposition. Elle ne peut plus changer.',
  CARD_CLOSED: 'Cette carte est clôturée. Elle ne peut plus changer.',
  VALIDATION_ERROR: 'Certaines informations sont incorrectes. Vérifiez la saisie.',
  MALFORMED_REQUEST: 'Certaines informations sont incorrectes. Vérifiez la saisie.',
};

/** Le serveur écrit le détail de ces erreurs pour le client : il contient un montant ou un nombre exact. */
const DETAIL_SHOWN = [
  'INVALID_LIMITS',
  'PREPAID_CEILING_EXCEEDED',
  'INSUFFICIENT_FUNDS',
  'PAYMENTS_PENDING',
  'TOO_MANY_VIRTUAL_CARDS',
  'ANONYMOUS_CARD_EXISTS',
  'CARD_NOT_ELIGIBLE',
  'WALLET_UNAVAILABLE',
];

/** Traduit une erreur du serveur en une phrase pour l'utilisateur. */
export function errorMessage(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (DETAIL_SHOWN.includes(error.error?.code)) {
      return error.error.detail;
    }
    return MESSAGES[error.error?.code] ?? 'Le service ne répond pas. Réessayez dans un instant.';
  }
  return 'Une erreur est survenue. Réessayez.';
}
