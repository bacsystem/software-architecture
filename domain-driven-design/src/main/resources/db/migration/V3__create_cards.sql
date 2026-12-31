CREATE SCHEMA cards;

CREATE TABLE cards.card (
    id                 UUID          PRIMARY KEY,
    -- Id de una cuenta del contexto Cuentas. Sin clave foránea: cada contexto puede cambiar sus tablas.
    account_id         UUID          NOT NULL,
    holder_name        VARCHAR(120)  NOT NULL,
    last_four          VARCHAR(4)    NOT NULL CHECK (last_four ~ '^[0-9]{4}$'),
    number_fingerprint VARCHAR(64)   NOT NULL UNIQUE,
    expires_on         DATE          NOT NULL,
    block_reasons      VARCHAR(20)[] NOT NULL DEFAULT '{}'
        CHECK (block_reasons <@ ARRAY['CARDHOLDER_REQUEST', 'ACCOUNT_FROZEN']::VARCHAR[]),
    cancelled_at       TIMESTAMPTZ,
    created_at         TIMESTAMPTZ   NOT NULL,
    CONSTRAINT card_cancelled_has_no_reasons
        CHECK (cancelled_at IS NULL OR cardinality(block_reasons) = 0)
);

-- Una sola tarjeta vigente por cuenta.
CREATE UNIQUE INDEX card_one_open_per_account_idx ON cards.card (account_id) WHERE cancelled_at IS NULL;

CREATE INDEX card_account_history_idx ON cards.card (account_id, created_at DESC);
