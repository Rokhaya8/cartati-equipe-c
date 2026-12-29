CREATE TABLE accounts (
    id             uuid PRIMARY KEY,
    account_number varchar(24)    NOT NULL UNIQUE,
    owner_id       uuid           NOT NULL,
    holder_name    varchar(201)   NOT NULL,
    balance        numeric(15, 2) NOT NULL,
    reserved       numeric(15, 2) NOT NULL DEFAULT 0,
    created_by     uuid           NOT NULL,
    created_at     timestamptz    NOT NULL,
    version        bigint         NOT NULL,
    CONSTRAINT accounts_reserved_check CHECK (reserved >= 0),
    -- Dernière sécurité : même si le code Java se trompe, la base refuse un disponible négatif.
    CONSTRAINT accounts_available_check CHECK (balance - reserved >= 0)
);
CREATE INDEX accounts_owner_idx ON accounts (owner_id);

CREATE TABLE cards (
    id              uuid PRIMARY KEY,
    account_id      uuid           NOT NULL REFERENCES accounts (id),
    type            varchar(20)    NOT NULL CHECK (type IN ('CLASSIQUE')),
    pan_encrypted   varchar(200)   NOT NULL,
    pan_fingerprint varchar(64)    NOT NULL UNIQUE,
    masked_pan      varchar(16)    NOT NULL,
    expiry          varchar(7)     NOT NULL,
    status          varchar(20)    NOT NULL CHECK (status IN ('ACTIVE', 'BLOQUEE', 'OPPOSEE')),
    daily_limit     numeric(15, 2) NOT NULL CHECK (daily_limit > 0),
    monthly_limit   numeric(15, 2) NOT NULL CHECK (monthly_limit > 0),
    created_by      uuid           NOT NULL,
    created_at      timestamptz    NOT NULL,
    version         bigint         NOT NULL
);
CREATE INDEX cards_account_idx ON cards (account_id);

-- Étape OTP. transaction_id unique : la même demande reçue deux fois n'envoie qu'un seul code.
CREATE TABLE payment_authentications (
    id             uuid PRIMARY KEY,
    transaction_id uuid           NOT NULL UNIQUE,
    request_hash   varchar(64)    NOT NULL,
    card_id        uuid REFERENCES cards (id),
    masked_pan     varchar(16),
    amount         numeric(15, 2) NOT NULL CHECK (amount > 0),
    merchant_id    uuid           NOT NULL,
    merchant_name  varchar(100)   NOT NULL,
    status         varchar(20)    NOT NULL CHECK (status IN ('EN_ATTENTE', 'VALIDEE', 'ECHOUEE', 'UTILISEE', 'REFUSEE')),
    refusal_code   varchar(30),
    otp_hash       varchar(64),
    attempts       integer        NOT NULL DEFAULT 0,
    expires_at     timestamptz,
    validated_at   timestamptz,
    created_at     timestamptz    NOT NULL,
    version        bigint         NOT NULL
);

-- transaction_id unique : la même demande reçue deux fois ne réserve qu'une seule fois.
CREATE TABLE authorizations (
    id                 uuid PRIMARY KEY,
    transaction_id     uuid           NOT NULL UNIQUE,
    request_hash       varchar(64)    NOT NULL,
    card_id            uuid REFERENCES cards (id),
    account_id         uuid REFERENCES accounts (id),
    masked_pan         varchar(16),
    amount             numeric(15, 2) NOT NULL CHECK (amount > 0),
    currency           varchar(3)     NOT NULL,
    channel            varchar(20)    NOT NULL CHECK (channel IN ('EN_LIGNE', 'TERMINAL')),
    merchant_id        uuid           NOT NULL,
    merchant_name      varchar(100)   NOT NULL,
    merchant_country   varchar(2)     NOT NULL,
    status             varchar(20)    NOT NULL CHECK (status IN ('AUTORISEE', 'REFUSEE', 'ANNULEE', 'CAPTUREE', 'REMBOURSEE')),
    refusal_code       varchar(30),
    authorization_code varchar(6),
    decided_at         timestamptz    NOT NULL,
    version            bigint         NOT NULL,
    CONSTRAINT authorizations_refusal_check CHECK ((status = 'REFUSEE') = (refusal_code IS NOT NULL))
);
CREATE INDEX authorizations_card_idx ON authorizations (card_id, decided_at);
CREATE INDEX authorizations_account_idx ON authorizations (account_id, decided_at);
