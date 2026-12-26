CREATE TABLE provider_account (
    id UUID PRIMARY KEY,
    email TEXT NOT NULL UNIQUE,
    phone TEXT NOT NULL UNIQUE,
    country_of_residence CHAR(2) NOT NULL,
    company_name TEXT NOT NULL,
    address TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('PENDING_ACTIVATION', 'ACTIVE')),
    activation_token_hash TEXT UNIQUE,
    activation_expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT provider_account_email_lowercase CHECK (email = lower(email)),
    CONSTRAINT provider_account_activation_pair CHECK (
        (activation_token_hash IS NULL) = (activation_expires_at IS NULL)
    )
);
