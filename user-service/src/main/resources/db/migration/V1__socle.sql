-- Schéma du socle, tel que Hibernate le créait.
CREATE TABLE users (
    id                   uuid PRIMARY KEY,
    phone_number         varchar(10)  NOT NULL UNIQUE,
    first_name           varchar(100) NOT NULL,
    last_name            varchar(100) NOT NULL,
    email                varchar(150),
    national_id          varchar(20)  NOT NULL UNIQUE,
    role                 varchar(20)  NOT NULL CONSTRAINT users_role_check CHECK (role IN ('ADMIN', 'AGENT', 'CLIENT')),
    status               varchar(20)  NOT NULL CONSTRAINT users_status_check CHECK (status IN ('ACTIVE', 'BLOCKED')),
    password_hash        varchar(100) NOT NULL,
    must_change_password boolean      NOT NULL,
    created_at           timestamptz  NOT NULL,
    created_by           uuid,
    version              bigint
);
