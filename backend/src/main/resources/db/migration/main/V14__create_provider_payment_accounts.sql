CREATE TABLE provider_payment_account (
    provider_id UUID PRIMARY KEY,
    client_id_encrypted BYTEA NOT NULL,
    client_secret_encrypted BYTEA NOT NULL,
    merchant_id TEXT NOT NULL UNIQUE,
    verified_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
