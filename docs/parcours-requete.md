# Parcours d'une requête dans le socle

Exemple : `GET /api/users/me` envoyé par un client.

## 1. Le chemin

```
Client (navigateur, Postman, curl)
   │  GET http://localhost:8080/api/users/me   + en-tête X-User-Id
   ▼
gateway-service (Spring Cloud Gateway, port 8080)
   │  - CorrelationIdFilter ajoute l'en-tête X-Correlation-Id
   │  - la route /api/users/** pointe vers lb://user-service
   │  - le nom user-service est résolu grâce à Eureka
   ▼
discovery-service (Eureka, port 8761)
   │  renvoie l'adresse d'une instance de user-service
   ▼
user-service (port 8081)
   │  - CorrelationIdFilter place l'identifiant dans les logs (MDC)
   │  - UserController.me() reçoit la requête
   │  - CurrentUserProvider.resolve() lit X-User-Id et retrouve l'utilisateur
   │    (refus si absent, inconnu, bloqué ou mot de passe à changer)
   │  - UserService.findById() applique la logique métier
   │  - UserRepository (Spring Data JPA) interroge la base
   ▼
PostgreSQL (base bankati_users, table users)
```

La réponse refait le chemin inverse. `UserMapper` transforme l'entité `User` en `UserResponse` : le hash du mot de passe ne sort jamais du service. En cas d'erreur, `GlobalExceptionHandler` renvoie une réponse JSON avec un code stable (par exemple `UNAUTHENTICATED`, `FORBIDDEN_OPERATION`).

## 2. Pourquoi X-User-Id n'est pas sûr

L'identité de l'appelant est lue dans l'en-tête `X-User-Id`, et c'est l'appelant lui-même qui écrit cet en-tête. Rien ne prouve qu'il est bien cet utilisateur :

- il n'y a ni signature, ni token, ni session ;
- la gateway transmet l'en-tête tel quel ;
- les identifiants circulent : `/api/auth/login` renvoie l'`userId`, et `GET /api/users` liste les utilisateurs.

Conséquence : quiconque connaît l'identifiant d'un administrateur peut envoyer `X-User-Id: <id de l'admin>` et obtenir ses droits (créer des agents, bloquer des comptes…).

Correction prévue : une authentification JWT. La connexion renvoie un token signé, la gateway (ou chaque service) vérifie la signature, et l'identité est lue dans le token, plus jamais dans un en-tête fourni par le client.

## 3. Vérification en local

- Eureka (http://localhost:8761) : USER-SERVICE et GATEWAY-SERVICE à l'état UP.
- `POST /api/auth/login` via la gateway avec l'administrateur initial : réponse `role: ADMIN`, `passwordChangeRequired: true`.
- `GET /api/users/me` sans `X-User-Id` : réponse 401 `UNAUTHENTICATED`.

## 4. Après la correction (CFL-79, CFL-80)

- La connexion (`POST /api/auth/login`) renvoie un JWT signé (RS256). Chaque service vérifie lui-même sa signature, son expiration, son émetteur et son destinataire, comme le demande la règle commune : vérification dans chaque service, pas seulement dans la gateway.
- `CurrentUserProvider` lit l'identité dans le jeton. L'en-tête `X-User-Id` n'est plus lu : l'envoyer ne donne aucun droit.
- La gateway fonctionne en liste blanche. Depuis un navigateur, seules `/api/auth/login` et `/api/auth/change-password` sont ouvertes côté authentification ; `/api/auth/service-token` (jetons des services) et les chemins `/internal/**` ne sont pas routés.
