CREATE TABLE card (
    id                 UUID         PRIMARY KEY,
    account_id         UUID         NOT NULL REFERENCES account (id),
    holder_name        VARCHAR(120) NOT NULL,
    last_four          VARCHAR(4)   NOT NULL CHECK (last_four ~ '^[0-9]{4}$'),
    number_fingerprint VARCHAR(64)  NOT NULL UNIQUE,
    expires_on         DATE         NOT NULL,
    status             VARCHAR(10)  NOT NULL CHECK (status IN ('ACTIVE', 'BLOCKED', 'CANCELLED')),
    created_at         TIMESTAMPTZ  NOT NULL
);

-- Una sola tarjeta vigente por cuenta.
CREATE UNIQUE INDEX card_one_open_per_account_idx ON card (account_id) WHERE status <> 'CANCELLED';

CREATE INDEX card_account_history_idx ON card (account_id, created_at DESC);
