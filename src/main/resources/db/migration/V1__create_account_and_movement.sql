CREATE SEQUENCE account_number_seq START WITH 1 MAXVALUE 99999999999999;

CREATE TABLE account (
    id             UUID           PRIMARY KEY,
    account_number VARCHAR(14)    NOT NULL UNIQUE,
    holder_name    VARCHAR(120)   NOT NULL,
    currency       VARCHAR(3)     NOT NULL CHECK (currency IN ('PEN', 'USD')),
    balance        NUMERIC(19, 2) NOT NULL CHECK (balance >= 0),
    created_at     TIMESTAMPTZ    NOT NULL
);

CREATE TABLE movement (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id    UUID           NOT NULL REFERENCES account (id),
    type          VARCHAR(20)    NOT NULL
        CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER_IN', 'TRANSFER_OUT')),
    amount        NUMERIC(19, 2) NOT NULL CHECK (amount > 0),
    balance_after NUMERIC(19, 2) NOT NULL CHECK (balance_after >= 0),
    transfer_id   UUID,
    created_at    TIMESTAMPTZ    NOT NULL,
    CHECK ((type IN ('TRANSFER_IN', 'TRANSFER_OUT')) = (transfer_id IS NOT NULL))
);

CREATE INDEX movement_account_history_idx ON movement (account_id, id DESC);
