-- Un esquema por contexto acotado. Ninguna clave foránea cruza de uno a otro.
CREATE SCHEMA customers;

CREATE TABLE customers.customer (
    id              UUID         PRIMARY KEY,
    document_type   VARCHAR(8)   NOT NULL CHECK (document_type IN ('DNI', 'CE', 'PASSPORT')),
    document_number VARCHAR(12)  NOT NULL,
    first_names     VARCHAR(50)  NOT NULL,
    last_names      VARCHAR(60)  NOT NULL,
    phone           VARCHAR(16)  NOT NULL CHECK (phone ~ '^\+519[0-9]{8}$'),
    email           VARCHAR(254) NOT NULL,
    status          VARCHAR(9)   NOT NULL CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    created_at      TIMESTAMPTZ  NOT NULL,
    CONSTRAINT customer_document_unique UNIQUE (document_type, document_number),
    CONSTRAINT customer_document_format CHECK (
        CASE document_type
            WHEN 'DNI' THEN document_number ~ '^[0-9]{8}$'
            WHEN 'CE' THEN document_number ~ '^[A-Z0-9]{9,12}$'
            WHEN 'PASSPORT' THEN document_number ~ '^[A-Z0-9]{6,12}$'
        END)
);
