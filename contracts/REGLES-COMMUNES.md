# Règles communes aux trois équipes

Version 1.3.0. Le dossier `contracts/` est **identique dans les trois dépôts**. Toute modification passe par une demande de changement approuvée par les équipes concernées, puis est recopiée partout avec un nouveau numéro de version.

| Fichier | Contenu |
|---|---|
| `common.yaml` | Types partagés : montants, statuts, codes de refus, erreurs |
| `switch-api.yaml` | A appelle B |
| `issuer-api.yaml` | B appelle C |
| `clearing-api.yaml` | C télécharge le fichier de compensation chez B |
| `tokenization-api.yaml` | Portefeuille mobile (phase 5) |
| `auth-api.yaml` | Connexion, jetons de service, clés publiques |
| `EVENEMENTS.md` | Messages RabbitMQ et format du fichier de compensation |
| `HYPOTHESES.md` | Choix faits quand le cahier des charges ne tranche pas |

Les API destinées aux écrans Angular n'appartiennent qu'à une équipe : elles seront documentées par le Swagger de chaque service.

## Services et ports locaux

| Dépôt | Service | Port | Base (port PostgreSQL) |
|---|---|---|---|
| cartati-emetteur | discovery-service | 8761 | aucune |
| cartati-emetteur | gateway-service | 8088 | aucune |
| cartati-emetteur | user-service | 8081 | `bankati_users` (5441) |
| cartati-emetteur | issuer-service | 8082 | `bankati_issuer` (5441) |
| cartati-emetteur | application porteur | 4300 | aucune |
| cartati-switch | switch-service | 8090 | `bankati_switch` (5442) |
| cartati-switch | tokenization-service | 8091 | `bankati_tokenization` (5442) |
| cartati-switch | RabbitMQ | 5672, console 15672 | aucune |
| cartati-acquereur | acquirer-service | 8070 | `bankati_acquirer` (5443) |
| cartati-acquereur | boutique, terminal, espace commerçant | 4200 | aucune |

Les navigateurs passent toujours par la gateway. Les services s'appellent directement entre eux. La gateway ne route **aucun** chemin `/internal/**`.

## Parcours d'un paiement en ligne

```mermaid
sequenceDiagram
    actor P as Client
    participant A as Équipe A
    participant B as Équipe B
    participant C as Équipe C
    P->>A: Paie la commande (carte)
    A->>A: Crée transactionId, EN_ATTENTE
    A->>B: POST /internal/authentications
    B->>B: Contrôles anti-fraude
    B->>C: POST /internal/authentications (routage BIN)
    C-->>P: Code OTP (boîte SMS simulée)
    C-->>A: OTP_REQUIS + authenticationId (via B)
    P->>C: Saisit le code sur la page de sa banque
    P->>A: Revient sur la boutique
    A->>B: POST /internal/authorizations (authenticationId, sans carte)
    B->>C: POST /internal/authorizations
    C->>C: Vérifie OTP, plafond, solde, puis réserve
    C-->>A: AUTORISEE ou REFUSEE (via B)
    A->>B: POST /internal/captures
    B->>C: POST /internal/captures (journée de compensation)
```

La carte ne circule qu'une fois. A n'a donc jamais besoin de la garder pendant que le client saisit son code.

## Statuts

```mermaid
stateDiagram-v2
    [*] --> EN_ATTENTE
    EN_ATTENTE --> AUTORISEE: C accepte
    EN_ATTENTE --> REFUSEE: C ou B refuse
    EN_ATTENTE --> ANNULEE: timeout puis reversal, ou abandon
    AUTORISEE --> ANNULEE: reversal, ou annulation du commerçant
    AUTORISEE --> CAPTUREE: capture
    CAPTUREE --> REMBOURSEE: cumul remboursé = montant capturé
    REFUSEE --> [*]
    ANNULEE --> [*]
    REMBOURSEE --> [*]
```

Toute autre transition est rejetée avec `409 INVALID_TRANSITION`. `REFUSEE`, `ANNULEE` et `REMBOURSEE` sont définitifs. Un remboursement partiel laisse le statut `CAPTUREE` et augmente `refundedTotal`.

## Codes de refus

| Code | Décidé par | Cas |
|---|---|---|
| `SOLDE_INSUFFISANT` | C | Disponible (solde moins réservations) inférieur au montant |
| `CARTE_BLOQUEE` | C | Opposition, blocage ou clôture. Carte virtuelle utilisée chez un autre commerçant que le premier. Paiement mobile avec une carte qui n'est dans aucun téléphone |
| `CARTE_EXPIREE` | C | Date dépassée au moment où C reçoit la demande. Carte virtuelle à usage unique déjà utilisée |
| `PLAFOND_DEPASSE` | C | Plafond journalier, mensuel, ou montant maximum de la carte virtuelle |
| `OTP_INVALIDE` | C | Code faux, expiré, absent ou trois échecs |
| `SUSPICION_FRAUDE` | B | Règle anti-fraude, ou cryptogramme inconnu, faux, expiré ou rejoué. La raison précise reste dans le journal de B |
| `BANQUE_INDISPONIBLE` | B | Connexion impossible, circuit ouvert ou service de jetons arrêté : la demande n'est jamais partie |
| `CARTE_INVALIDE` | B ou C | BIN inconnu, numéro inexistant ou CVV faux |

Un refus est une réponse **200** avec `status: REFUSEE`. Les codes HTTP 4xx signalent un message incorrect, pas une décision bancaire.

## Délais

| Appel | Connexion | Réponse | Si le délai est dépassé |
|---|---|---|---|
| B vers C, autorisation | 1 s | 5 s | Reversal enregistré en base, réponse 202 à A |
| B vers C, authentification | 1 s | 5 s | `REFUSEE` / `BANQUE_INDISPONIBLE`, aucun argent en jeu |
| B vers C, annulation, capture, remboursement | 1 s | 5 s | Renvoi avec le même identifiant |
| switch-service vers tokenization-service | 0,5 s | 1 s | `REFUSEE` / `BANQUE_INDISPONIBLE`, aucun argent en jeu |
| C vers tokenization-service | 1 s | 3 s | Ajout au téléphone : erreur 503. Effacement : renvoyé jusqu'à confirmation |
| A vers B | 1 s | 8 s | A reste `EN_ATTENTE` et interroge B |
| Navigateur vers A | - | 12 s | L'écran affiche « en attente » |

- Chaque appelant attend plus longtemps que le service qu'il appelle.
- **Renvois** : 1 s, 2 s, 4 s, 8 s, puis toutes les 60 s, jusqu'à confirmation. Ils sont lus en base, donc un redémarrage n'en perd aucun.
- **Autorisation** : aucun renvoi automatique.
- **Annulation plus forte que l'autorisation** : dès qu'une annulation est enregistrée chez B, une réponse tardive de C ne compte plus.
- **Arrêt de B pendant une autorisation** : au redémarrage, B annule toute demande partie depuis plus de 15 s et restée sans réponse. Un paiement au terminal reçu mais jamais envoyé à C est annulé aussi, sans prévenir C.
- **Circuit breaker de B** : ouvert à 50 % d'échecs sur 10 appels, pendant 30 s, puis 3 appels de test. Il ne bloque jamais les annulations, car l'argent du client est peut-être réservé.
- **Connexion refusée ou réponse perdue ?** Si la connexion n'a pas pu s'établir, la demande n'est pas partie : refus simple. Dans tous les autres cas (timeout, erreur 5xx, coupure), il y a un doute : reversal.
- **A sort de EN_ATTENTE** en appelant `GET /internal/transactions/{id}` toutes les 5 s. Sur 404, et si la demande est partie depuis plus de 12 s, A envoie une annulation.

## Capture, remboursement et compensation

- **Argent** : l'autorisation réserve, la capture débite, le remboursement crédite. Le montant capturé est toujours le montant autorisé.
- **Une seule issue** : dès qu'une capture est demandée, l'annulation est refusée (`409 INVALID_TRANSITION`). Il faut rembourser.
- **Remboursements** : `refundId` est créé par A. Le total, demandes en attente comprises, ne dépasse jamais le montant capturé.
- **Capture automatique** : A encaisse à 22:30 UTC les paiements autorisés que le commerçant a oubliés.
- **Clôture** : B ferme la journée à 23:00 UTC, écrit le fichier, puis annonce `clearing.file.generated`. L'annonce est écrite en base avec le fichier (table `outbox_messages`), donc RabbitMQ peut être arrêté sans rien perdre.

## Portefeuille mobile

```mermaid
sequenceDiagram
    actor P as Téléphone
    participant A as Équipe A
    participant B as switch-service
    participant T as tokenization-service
    participant C as Équipe C
    P->>C: Ajouter ma carte
    C->>T: POST /internal/tokens (numéro)
    T-->>P: jeton + deviceKey, une seule fois (via C)
    P->>A: QR code (jeton, compteur, cryptogramme)
    A->>B: POST /internal/authorizations (JETON)
    B->>T: POST /internal/tokens/resolutions
    T-->>B: numéro, ou raison du refus
    B->>C: POST /internal/authorizations (PORTEFEUILLE)
    C-->>A: AUTORISEE ou REFUSEE (via B)
```

Le numéro de carte ne passe jamais par le téléphone ni par A. Un cryptogramme refusé n'arrive jamais chez C.

## Mode panne

L'enseignant choisit une panne sur `/api/switch/failure-mode` ou sur la page `/enseignant/index.html`. Elle s'arrête seule après 10 minutes.

| Panne | Ce que B simule | Résultat attendu |
|---|---|---|
| `BANQUE_LENTE` | La demande d'autorisation arrive chez C après 8 s, B n'attend que 5 s | `ANNULEE`. La demande tardive ne réserve rien |
| `BANQUE_INDISPONIBLE` | Aucune connexion vers C, annulations comprises | `REFUSEE`, `BANQUE_INDISPONIBLE` |
| `REPONSE_PERDUE` | C réserve, mais B ne reçoit pas la réponse | `ANNULEE`. La réservation est libérée |
| `MESSAGE_DUPLIQUE` | La même demande part deux fois en même temps | `AUTORISEE`. Une seule réservation |

## Règles obligatoires dans le code

1. **Montants** : `long` en centimes dans les messages, `BigDecimal` dans le code. Jamais `double` ni `float`.
2. **Piège Jackson** : par défaut, `19.99` reçu dans un `long` devient `19` sans erreur. Chaque service doit régler `spring.jackson.deserialization.accept-float-as-int: false`.
3. **Idempotence** : contrainte `UNIQUE` en base sur `transactionId` (ou `refundId`). Le contenu est comparé : identique, même réponse ; différent, `409 IDEMPOTENCY_CONFLICT`.
4. **Concurrence** : verrou de ligne ou `@Version` sur le solde, et contrainte `CHECK` interdisant un disponible négatif.
5. **`@Transactional`** : pas d'appel d'une méthode à une autre dans la même classe, pas d'appel HTTP à l'intérieur.
6. **Journaux** : `transactionId` et `correlationId` sur chaque ligne. Jamais de numéro complet, CVV, OTP, jeton ou mot de passe. Attention aux `toString()` automatiques des `record`.
7. **Dates** : `Instant` en UTC, format ISO 8601.
8. **Erreurs** : format `ProblemDetail` du socle, avec le champ `code`.

## Sécurité

| Sujet | Règle |
|---|---|
| Utilisateurs | JWT RS256 de 30 minutes émis par user-service, avec `sub`, `role` et `aud: cartati-front` |
| Services | JWT de 5 minutes, avec `sub` = service appelant et `aud` = service appelé |
| Vérification | Dans **chaque** service, pas seulement dans la gateway |
| Appartenance | Un client ne voit que ses cartes, un commerçant que ses transactions |
| Stockage chez C | Numéro chiffré (AES-GCM) avec une empreinte HMAC pour la recherche. CVV recalculé, jamais stocké |
| Stockage chez A et B | Numéro masqué. B garde aussi une empreinte HMAC pour l'anti-fraude |
| Coffre des jetons | Numéro et clé du téléphone chiffrés (AES-GCM), effacés quand le jeton est supprimé |
| OTP | 6 chiffres, haché, 3 minutes, 3 essais |
| Prix | Calculé par A à partir de son catalogue, jamais reçu du navigateur |
| Mode panne | Rôle `ENSEIGNANT` uniquement |

BIN de démonstration : `999901` classique, `999902` prépayée, `999903` virtuelle. Ils commencent par 9 pour ne correspondre à aucune vraie carte.
