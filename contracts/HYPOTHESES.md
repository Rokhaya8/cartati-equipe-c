# Hypothèses à valider

Le cahier des charges ne tranche pas ces points. Chaque choix ci-dessous est une **proposition**, à faire valider par l'encadrant avant de coder.

## À décider en priorité

| N° | Question | Proposition | Pourquoi |
|---|---|---|---|
| H1 | Le numéro doit être « masqué partout sauf chez l'émetteur », mais A le saisit et B le transmet | Il transite en mémoire chez A et B, sans être stocké ni journalisé | B doit lire le BIN pour router |
| H2 | Débit à l'autorisation ou plus tard ? | Réservation à l'autorisation, débit à la capture | Le statut `CAPTUREE` existe dans le cahier |
| H3 | Qui déclenche la capture ? | A : bouton du commerçant, et envoi automatique à 22:30 UTC | Laisse au commerçant le temps d'annuler |
| H4 | Quand demander l'OTP ? | Avant l'autorisation, dans une étape séparée | Le client met plus de 5 s à saisir un code |
| H5 | Qui gère l'authentification ? | user-service, pour les trois équipes | C'est le service utilisateurs du socle |
| H6 | Rôles manquants dans le socle | Ajout de `COMMERCANT` et `ENSEIGNANT`, créés par un ADMIN | Espace commerçant et mode panne |

## Paiement

| N° | Question | Proposition |
|---|---|---|
| H7 | Devise | Dirham (MAD) uniquement, car le socle attend des numéros marocains |
| H8 | Numéro inconnu ou CVV faux | Nouveau code `CARTE_INVALIDE`, sans préciser lequel des deux |
| H9 | Statut d'un remboursement partiel | Reste `CAPTUREE`, avec un cumul remboursé |
| H10 | Reversal reçu avant sa demande | C mémorise l'identifiant comme `ANNULEE` |
| H11 | Capture partielle | Non prévue |
| H12 | Paiement au terminal | Ni OTP ni code PIN, le cahier ne les demandant qu'en ligne |
| H13 | Client qui abandonne à l'étape OTP | Annulation automatique après 10 minutes |

## Cartes

| N° | Question du cahier | Proposition |
|---|---|---|
| H14 | Une carte virtuelle expire pendant une autorisation | Seule compte l'heure de réception chez C. Une autorisation accordée reste valable |
| H15 | Remboursement sur une carte virtuelle expirée | Accepté, crédité sur le compte rattaché |
| H16 | Paiement mobile rejoué | Refusé par B à la vérification du cryptogramme, avant tout appel à C |
| H17 | Recharge et paiement simultanés | Même verrou pour les deux opérations |
| H18 | Remboursement sur une carte prépayée clôturée | Crédité sur le compte bancaire indiqué à la clôture |

## Valeurs de démonstration

| N° | Sujet | Valeur proposée |
|---|---|---|
| H19 | Fréquence anormale | Plus de 5 demandes par minute pour une carte |
| H20 | Montant inhabituel | Plus de 20 000,00 DH |
| H21 | Pays incohérent | Deux pays différents en moins d'une heure |
| H22 | Plafonds carte classique | 5 000,00 DH par jour, 20 000,00 DH par mois |
| H23 | Carte prépayée | Solde maximum 2 000,00 DH anonyme, 20 000,00 DH vérifiée |
| H24 | Carte virtuelle | Durée de 1 à 24 heures |

Ces valeurs sont des exemples. Elles ne viennent d'aucun texte réglementaire et seront modifiables par configuration.

## Ajouts décidés pendant la phase 1

| N° | Sujet | Proposition |
|---|---|---|
| H25 | Écran interne pour l'agent de la banque | Non demandé par le cahier. Ajout de notre part, pour que la démonstration ne passe pas par Swagger |
| H26 | Moment du contrôle anti-fraude | Dès que la carte arrive chez B : à l'authentification en ligne, à l'autorisation au terminal. Sinon, un OTP serait envoyé pour rien, et on pourrait essayer 1 000 CVV sans être freiné |
| H27 | Journée des plafonds | De 00:00 à 24:00 UTC, comme toutes les dates du projet |
| H28 | Compte bloqué après 5 échecs de connexion | Un ADMIN le débloque. Prévoir deux ADMIN, sinon le seul administrateur peut rester bloqué |

## Ajouts décidés pendant la phase 2

| N° | Sujet | Proposition |
|---|---|---|
| H29 | Où choisir la panne | Page simple servie par le switch, pour le rôle `ENSEIGNANT`. Le cahier demande un « point d'administration » sans décrire d'écran |
| H30 | Moment des pannes | Elles touchent l'autorisation, seul moment où l'argent est réservé. `BANQUE_INDISPONIBLE` touche tous les échanges avec C |
| H31 | Panne oubliée | Arrêt automatique après 10 minutes, et retour à la normale au redémarrage |
| H32 | Renvoi des annulations | Écrit en base, pas avec le `Retry` de Resilience4j : celui-ci garde ses essais en mémoire et les perd si B s'arrête. `Retry` sert seulement à obtenir le jeton de service |
| H33 | Plafonds choisis par le client | Au maximum 10 000,00 DH par jour et 40 000,00 DH par mois |
| H34 | Recherche d'un client par l'agent | Par numéro de téléphone exact. Un agent ne trouve que des clients |

## Ajouts décidés pendant la phase 3

| N° | Sujet | Proposition |
|---|---|---|
| H35 | Clôture à la main | L'enseignant peut clôturer avant 23:00 pour la démonstration. La journée suivante s'ouvre aussitôt |
| H36 | Switch arrêté plusieurs jours | Une seule clôture au redémarrage. Les jours sans service n'ont pas de fichier |
| H37 | Opération pas encore confirmée par C à la clôture | Elle est dans le fichier. Un écart peut donc apparaître, puis disparaître avec « Comparer à nouveau » |
| H38 | Capture automatique oubliée | Si A était arrêté à 22:30, les paiements restants sont encaissés au redémarrage |
| H39 | Annuler après une demande de capture | Impossible, même si C n'a pas encore confirmé. Sinon, un achat pourrait être débité et annulé |
| H40 | Prévenir le client | Un SMS simulé à chaque remboursement |
| H41 | Montrer un écart | Option « oublier la dernière opération » réservée à l'enseignant. Le fichier est faux exprès |
| H42 | Fichier rejeté | L'agent peut le redemander à B. Rien n'est importé tant que l'empreinte est fausse |

## Ajouts décidés pendant la phase 4

| N° | Sujet | Proposition |
|---|---|---|
| H43 | Carte prépayée « anonyme » | L'agent n'a pas vérifié la pièce d'identité. Le client a quand même un accès à l'application, car l'OTP a besoin d'un téléphone |
| H44 | Nombre de cartes anonymes | Une seule ouverte par client. Sinon, dix cartes de 2 000,00 DH contourneraient le maximum |
| H45 | Maximum de la carte prépayée | Vérifié à chaque recharge, jamais pour un remboursement : l'argent du client ne peut pas être refusé |
| H46 | Clôture d'une carte prépayée | Refusée si un paiement est en cours. Possible même en opposition, pour rendre l'argent |
| H47 | Montant de la carte virtuelle | Total de tous ses paiements, 5 000,00 DH au plus. Cinq cartes en cours par compte |
| H48 | Codes de refus de la carte virtuelle | Le cahier impose huit codes. Déjà utilisée : `CARTE_EXPIREE`. Autre commerçant : `CARTE_BLOQUEE`. Trop cher : `PLAFOND_DEPASSE` |
| H49 | Paiement annulé avec une carte virtuelle | Il ne compte pas : la carte peut resservir |
| H50 | Plafonds de la carte classique | Les paiements virtuels n'y comptent pas, chaque carte a ses propres limites |

## Ajouts décidés pendant la phase 5

| N° | Sujet | Proposition |
|---|---|---|
| H51 | Le téléphone | Le navigateur joue ce rôle. La clé est « non extractible » : le code peut s'en servir, pas la lire. Un vrai téléphone utiliserait une puce sécurisée |
| H52 | Durée d'un QR code | 60 secondes, et 10 secondes d'avance tolérées sur l'horloge du téléphone |
| H53 | Nombre de téléphones | Un seul par carte. L'ajouter ailleurs déconnecte le premier |
| H54 | Carte bloquée, en opposition ou clôturée | Elle sort du téléphone. La débloquer ne la remet pas |
| H55 | Carte ajoutée par un voleur | Un SMS prévient le client à chaque ajout |
| H56 | Cartes acceptées | Classique et prépayée. Une carte virtuelle sert en ligne, pas dans un téléphone |
| H57 | Double contrôle | B vérifie le cryptogramme. C vérifie que la carte est bien dans un téléphone, car ce message n'a pas de CVV |

## Points à signaler à l'encadrant

- Le cahier annonce un **README** dans le socle. Il n'y en a pas dans l'archive reçue.
- Le projet porte trois noms : CARTATI (cahier), Bankati (code) et CardFlow (Maven, clé Jira CFL). Le code garde `com.bankati`.
- Le **traçage distribué** est classé « recommandé », mais la soutenance demande de le montrer. **À faire** : pas encore commencé (Zipkin, avec Prometheus et Grafana).
- « Deux retraits simultanés » figure dans les tests de soutenance, alors qu'aucun retrait n'est décrit. Nous le comprenons comme deux paiements simultanés.
