CREATE SCHEMA accounts;

CREATE SEQUENCE accounts.account_number_seq START WITH 1 MAXVALUE 99999999999999;

CREATE TABLE accounts.account (
    id             UUID           PRIMARY KEY,
    account_number VARCHAR(14)    NOT NULL UNIQUE,
    -- Id de un cliente del contexto Clientes. Sin clave foránea: cada contexto puede cambiar sus tablas.
    holder_id      UUID           NOT NULL,
    holder_name    VARCHAR(120)   NOT NULL,
    currency       VARCHAR(3)     NOT NULL CHECK (currency IN ('PEN', 'USD')),
    balance        NUMERIC(19, 2) NOT NULL CHECK (balance >= 0),
    -- En la propia fila y no en otra tabla: quien espera el bloqueo de la fila lee siempre los motivos actuales.
    freeze_reasons VARCHAR(20)[]  NOT NULL DEFAULT '{}'
        CHECK (freeze_reasons <@ ARRAY['HOLDER_SUSPENDED', 'BANK_ORDER']::VARCHAR[]),
    outflow_day    DATE           NOT NULL,
    outflow_amount NUMERIC(19, 2) NOT NULL CHECK (outflow_amount >= 0),
    closed_at      TIMESTAMPTZ,
    created_at     TIMESTAMPTZ    NOT NULL,
    CONSTRAINT account_closed_is_empty
        CHECK (closed_at IS NULL OR (balance = 0 AND cardinality(freeze_reasons) = 0))
);

CREATE INDEX account_holder_idx ON accounts.account (holder_id, created_at DESC, id DESC);

CREATE TABLE accounts.movement (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id    UUID           NOT NULL REFERENCES accounts.account (id),
    type          VARCHAR(20)    NOT NULL
        CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER_IN', 'TRANSFER_OUT')),
    amount        NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    balance_after NUMERIC(19, 2) NOT NULL CHECK (balance_after >= 0),
    transfer_id   UUID,
    created_at    TIMESTAMPTZ    NOT NULL,
    CHECK ((type IN ('TRANSFER_IN', 'TRANSFER_OUT')) = (transfer_id IS NOT NULL))
);

CREATE INDEX movement_account_history_idx ON accounts.movement (account_id, id DESC);
