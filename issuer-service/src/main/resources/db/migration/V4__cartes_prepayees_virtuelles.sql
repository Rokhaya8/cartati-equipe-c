-- Carte prépayée : elle a son propre compte (type PREPAYE). Réserver, débiter et rembourser
-- suivent donc exactement les mêmes règles que pour un compte courant, découvert interdit compris.
ALTER TABLE accounts
    ADD COLUMN type varchar(20) NOT NULL DEFAULT 'COURANT' CHECK (type IN ('COURANT', 'PREPAYE')),
    ADD COLUMN verification_level varchar(20) CHECK (verification_level IN ('ANONYME', 'VERIFIEE')),
    ADD COLUMN closed_at timestamptz,
    -- Compte bancaire choisi à la clôture : il reçoit aussi les remboursements arrivés plus tard.
    ADD COLUMN closed_to_account_id uuid REFERENCES accounts (id),
    ADD CONSTRAINT accounts_level_check CHECK ((type = 'PREPAYE') = (verification_level IS NOT NULL)),
    ADD CONSTRAINT accounts_closed_check CHECK ((closed_at IS NULL) = (closed_to_account_id IS NULL)),
    ADD CONSTRAINT accounts_closed_empty_check CHECK (closed_at IS NULL OR (balance = 0 AND reserved = 0));
ALTER TABLE accounts ALTER COLUMN type DROP DEFAULT;

-- Une seule carte anonyme ouverte par client : sinon, dix cartes suffiraient à contourner le plafond.
CREATE UNIQUE INDEX accounts_one_anonymous_idx ON accounts (owner_id)
    WHERE verification_level = 'ANONYME' AND closed_at IS NULL;

ALTER TABLE cards DROP CONSTRAINT cards_type_check;
ALTER TABLE cards DROP CONSTRAINT cards_status_check;
ALTER TABLE cards
    ADD CONSTRAINT cards_type_check CHECK (type IN ('CLASSIQUE', 'PREPAYEE', 'VIRTUELLE')),
    ADD CONSTRAINT cards_status_check CHECK (status IN ('ACTIVE', 'BLOQUEE', 'OPPOSEE', 'CLOTUREE')),
    -- Carte virtuelle seulement. Le montant maximum est la somme de TOUS ses paiements.
    ADD COLUMN max_amount numeric(15, 2) CHECK (max_amount > 0),
    ADD COLUMN expires_at timestamptz,
    ADD COLUMN single_use boolean,
    ADD COLUMN single_merchant boolean,
    ADD CONSTRAINT cards_virtual_check CHECK (
        num_nulls(max_amount, expires_at, single_use, single_merchant) = CASE WHEN type = 'VIRTUELLE' THEN 0 ELSE 4 END);

-- Recharges et clôtures. L'identifiant d'une recharge est choisi par l'écran : reçue deux fois, elle ne compte qu'une fois.
CREATE TABLE transfers (
    id              uuid PRIMARY KEY,
    type            varchar(20)    NOT NULL CHECK (type IN ('RECHARGE', 'CLOTURE')),
    card_id         uuid           NOT NULL REFERENCES cards (id),
    -- Vide pour des espèces déposées au guichet.
    from_account_id uuid REFERENCES accounts (id),
    to_account_id   uuid           NOT NULL REFERENCES accounts (id),
    amount          numeric(15, 2) NOT NULL CHECK (amount > 0),
    created_by      uuid           NOT NULL,
    created_at      timestamptz    NOT NULL
);
CREATE INDEX transfers_card_idx ON transfers (card_id, created_at);
