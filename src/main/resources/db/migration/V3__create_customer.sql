CREATE TABLE customer (
    id              UUID         PRIMARY KEY,
    document_type   VARCHAR(8)   NOT NULL CHECK (document_type IN ('DNI', 'CE', 'PASSPORT')),
    document_number VARCHAR(12)  NOT NULL,
    first_names     VARCHAR(50)  NOT NULL,
    last_names      VARCHAR(60)  NOT NULL,
    phone           VARCHAR(16)  NOT NULL CHECK (phone ~ '^\+519[0-9]{8}$'),
    email           VARCHAR(254) NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT customer_document_unique UNIQUE (document_type, document_number),
    CONSTRAINT customer_document_format CHECK (
        CASE document_type
            WHEN 'DNI' THEN document_number ~ '^[0-9]{8}$'
            WHEN 'CE' THEN document_number ~ '^[A-Z0-9]{9,12}$'
            WHEN 'PASSPORT' THEN document_number ~ '^[A-Z0-9]{6,12}$'
        END)
);

-- Las cuentas anteriores no tienen cliente; las nuevas lo exigen. Un CHECK ... NOT VALID no sirve:
-- PostgreSQL lo evalúa en cada UPDATE y rechazaría los depósitos en las cuentas anteriores.
ALTER TABLE account
    ADD COLUMN customer_id UUID REFERENCES customer (id),
    ADD COLUMN legacy_holder BOOLEAN NOT NULL DEFAULT true;
ALTER TABLE account ALTER COLUMN legacy_holder SET DEFAULT false;
ALTER TABLE account ADD CONSTRAINT account_customer_required
    CHECK (customer_id IS NOT NULL OR legacy_holder);

CREATE INDEX account_customer_idx ON account (customer_id, created_at DESC, id DESC);
