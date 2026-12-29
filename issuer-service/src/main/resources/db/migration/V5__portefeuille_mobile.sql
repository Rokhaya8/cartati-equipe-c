-- Cartes ajoutées à un téléphone. Le jeton est créé par tokenization-service (équipe B).
-- La clé du téléphone n'est jamais gardée ici : elle passe de B au téléphone, une seule fois.
CREATE TABLE wallet_tokens (
    token           varchar(28) PRIMARY KEY,
    card_id         uuid        NOT NULL REFERENCES cards (id),
    created_at      timestamptz NOT NULL,
    -- Retiré : la banque refuse tout de suite. Le jeton est ensuite effacé chez B, avec de nouveaux essais si B est arrêté.
    removed_at      timestamptz,
    erased_at       timestamptz,
    attempts        integer     NOT NULL DEFAULT 0,
    next_attempt_at timestamptz,
    CONSTRAINT wallet_tokens_removed_check CHECK ((removed_at IS NULL) = (next_attempt_at IS NULL)),
    CONSTRAINT wallet_tokens_erased_check CHECK (erased_at IS NULL OR removed_at IS NOT NULL)
);
-- Une carte n'est active que sur un seul téléphone à la fois.
CREATE UNIQUE INDEX wallet_tokens_live_idx ON wallet_tokens (card_id) WHERE removed_at IS NULL;
CREATE INDEX wallet_tokens_to_erase_idx ON wallet_tokens (next_attempt_at) WHERE removed_at IS NOT NULL AND erased_at IS NULL;
