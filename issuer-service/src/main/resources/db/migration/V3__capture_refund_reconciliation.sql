-- Débit réel (capture) et remboursements.
ALTER TABLE authorizations
    ADD COLUMN captured_at    timestamptz,
    -- Journée de compensation, fixée par le switch : les deux banques classent l'opération le même jour.
    ADD COLUMN clearing_date  date,
    ADD COLUMN refunded_total numeric(15, 2) NOT NULL DEFAULT 0,
    ADD CONSTRAINT authorizations_captured_check CHECK (
        (status IN ('CAPTUREE', 'REMBOURSEE')) = (captured_at IS NOT NULL AND clearing_date IS NOT NULL)),
    -- Dernière sécurité : la base refuse de rembourser plus que le montant payé.
    ADD CONSTRAINT authorizations_refunded_check CHECK (
        refunded_total = 0
        OR (refunded_total > 0 AND refunded_total <= amount AND status IN ('CAPTUREE', 'REMBOURSEE'))),
    ADD CONSTRAINT authorizations_fully_refunded_check CHECK (status <> 'REMBOURSEE' OR refunded_total = amount);
CREATE INDEX authorizations_clearing_idx ON authorizations (clearing_date) WHERE clearing_date IS NOT NULL;

-- id est créé par l'équipe A, un par remboursement. Clé primaire : reçu deux fois, il n'est crédité qu'une fois.
CREATE TABLE refunds (
    id                  uuid PRIMARY KEY,
    transaction_id      uuid           NOT NULL REFERENCES authorizations (transaction_id),
    amount              numeric(15, 2) NOT NULL CHECK (amount > 0),
    credited_account_id uuid           NOT NULL REFERENCES accounts (id),
    clearing_date       date           NOT NULL,
    created_at          timestamptz    NOT NULL
);
CREATE INDEX refunds_transaction_idx ON refunds (transaction_id);
CREATE INDEX refunds_clearing_idx ON refunds (clearing_date);

-- Fichiers de compensation annoncés par le switch. La clé primaire fait ignorer un fichier annoncé deux fois.
CREATE TABLE clearing_files (
    id               uuid PRIMARY KEY,
    clearing_date    date        NOT NULL,
    sha256           varchar(64) NOT NULL,
    status           varchar(20) NOT NULL CHECK (status IN ('A_IMPORTER', 'IMPORTE', 'REJETE')),
    rejection_reason varchar(200),
    -- Fichier tel que reçu : la comparaison peut être refaite sans le redemander.
    content          text,
    line_count       integer,
    captures_total   numeric(15, 2),
    refunds_total    numeric(15, 2),
    attempts         integer     NOT NULL DEFAULT 0,
    next_attempt_at  timestamptz NOT NULL,
    announced_at     timestamptz NOT NULL,
    processed_at     timestamptz,
    compared_at      timestamptz,
    CONSTRAINT clearing_files_rejected_check CHECK ((status = 'REJETE') = (rejection_reason IS NOT NULL)),
    CONSTRAINT clearing_files_imported_check CHECK (
        status <> 'IMPORTE' OR num_nulls(content, line_count, captures_total, refunds_total) = 0)
);
CREATE INDEX clearing_files_waiting_idx ON clearing_files (next_attempt_at) WHERE status = 'A_IMPORTER';

-- Un écart est montré à un agent. Aucun solde n'est corrigé automatiquement.
CREATE TABLE reconciliation_gaps (
    id             bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    file_id        uuid        NOT NULL REFERENCES clearing_files (id),
    operation_id   uuid        NOT NULL,
    transaction_id uuid        NOT NULL,
    type           varchar(20) NOT NULL
        CHECK (type IN ('ABSENTE_EMETTEUR', 'ABSENTE_SWITCH', 'MONTANT_DIFFERENT', 'STATUT_DIFFERENT')),
    switch_amount  numeric(15, 2),
    issuer_amount  numeric(15, 2),
    detected_at    timestamptz NOT NULL,
    UNIQUE (file_id, operation_id)
);
