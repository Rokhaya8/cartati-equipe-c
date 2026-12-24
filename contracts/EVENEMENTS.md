# Événements et fichier de compensation

## RabbitMQ

Exchange `cartati.events`, type `topic`, durable. Messages JSON persistants. Un message peut arriver deux fois : chaque consommateur ignore un `eventId` déjà traité.

| Clé de routage | Émetteur | Consommateur | File |
|---|---|---|---|
| `clearing.file.ready` | switch-service | issuer-service | `issuer.clearing-files` |

```json
{
  "eventId": "0c5e8b52-6c1f-4f0e-9a55-5f2b1e7f6c10",
  "occurredAt": "2026-12-22T23:00:05Z",
  "fileId": "5b0c1f8e-3a53-4c56-9f0a-1c2e8f0c7a11",
  "clearingDate": "2026-12-22",
  "lineCount": 3,
  "sha256": "empreinte en hexadécimal, 64 caractères"
}
```

L'événement annonce seulement que le fichier est prêt. C le télécharge ensuite avec `clearing-api.yaml`. Si l'événement est perdu, C retrouve le fichier par sa date.

Les notifications au porteur restent internes à issuer-service.

## Fichier de compensation

Un fichier par banque émettrice et par journée. CSV en UTF-8, séparateur `;`, fins de ligne `LF`. Il ne contient aucun numéro complet.

```text
H;1.0;5b0c1f8e-3a53-4c56-9f0a-1c2e8f0c7a11;2026-12-22;BANQUE_A;BANQUE_C;2026-12-22T23:00:05Z
D;CAPTURE;7f3a1c52-2f0e-4b6d-9f57-0c1f5a4e8d21;7f3a1c52-2f0e-4b6d-9f57-0c1f5a4e8d21;5000;MAD;2026-12-22T10:12:00Z;999901******0011
D;CAPTURE;b1d2c3e4-0f1a-4b2c-8d3e-4f5a6b7c8d9e;b1d2c3e4-0f1a-4b2c-8d3e-4f5a6b7c8d9e;3000;MAD;2026-12-22T11:40:00Z;999901******0011
D;REMBOURSEMENT;c9a8b7d6-5e4f-4a3b-9c2d-1e0f9a8b7c6d;7f3a1c52-2f0e-4b6d-9f57-0c1f5a4e8d21;2000;MAD;2026-12-22T15:05:00Z;999901******0011
T;3;8000;2000;6000
```

| Ligne | Colonnes |
|---|---|
| `H` | version, fileId, journée, banque acquéreur, banque émettrice, date de génération |
| `D` | type, operationId, transactionId, montant, devise, date, numéro masqué |
| `T` | nombre de lignes D, total des captures, total des remboursements, net dû par l'émetteur |

`operationId` vaut `transactionId` pour une capture et `refundId` pour un remboursement. Un net négatif signifie que l'acquéreur doit de l'argent à l'émetteur.

**Journée.** B fixe `clearingDate` quand il accepte l'opération, et l'envoie à C dans le même message. Les deux banques classent ainsi l'opération le même jour. La clôture se fait à 23:00 UTC.

**Import chez C.** Vérifier l'empreinte, puis le nombre de lignes et les totaux. Refuser le fichier entier si un contrôle échoue. Un `fileId` déjà importé est ignoré.

## Types d'écart

| Type | Signification |
|---|---|
| `ABSENTE_EMETTEUR` | Dans le fichier, inconnue de C |
| `ABSENTE_SWITCH` | Chez C pour cette journée, absente du fichier |
| `MONTANT_DIFFERENT` | Même identifiant, montants différents |
| `STATUT_DIFFERENT` | Connue de C, mais ni capturée ni remboursée |

La comparaison se fait ligne à ligne sur `operationId`, jamais seulement sur les totaux. Un écart est signalé à un agent. Aucun solde n'est corrigé automatiquement.
