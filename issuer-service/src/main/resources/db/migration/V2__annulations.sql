-- Une annulation peut arriver AVANT la demande qu'elle annule (banque lente, message en retard).
-- On garde alors une ligne presque vide, au statut ANNULEE. Comme transaction_id est UNIQUE,
-- la demande en retard ne peut plus rien réserver, même si les deux arrivent au même instant.
ALTER TABLE authorizations
    ALTER COLUMN request_hash DROP NOT NULL,
    ALTER COLUMN amount DROP NOT NULL,
    ALTER COLUMN currency DROP NOT NULL,
    ALTER COLUMN channel DROP NOT NULL,
    ALTER COLUMN merchant_id DROP NOT NULL,
    ALTER COLUMN merchant_name DROP NOT NULL,
    ALTER COLUMN merchant_country DROP NOT NULL,
    ADD COLUMN cancelled_at timestamptz,
    ADD COLUMN cancellation_reason varchar(20)
        CHECK (cancellation_reason IN ('TIMEOUT', 'COMMERCANT', 'ABANDON_CLIENT')),
    ADD CONSTRAINT authorizations_cancelled_check CHECK ((status = 'ANNULEE') = (cancelled_at IS NOT NULL)),
    -- Seule une annulation arrivée en premier a le droit d'être vide.
    ADD CONSTRAINT authorizations_content_check CHECK (
        num_nulls(request_hash, amount, currency, channel, merchant_id, merchant_name, merchant_country) = 0
        OR (status = 'ANNULEE' AND request_hash IS NULL AND amount IS NULL AND account_id IS NULL));
