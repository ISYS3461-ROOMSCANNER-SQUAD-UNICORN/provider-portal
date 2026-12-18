CREATE TABLE provider_account (
    id UUID PRIMARY KEY,
    email TEXT NOT NULL UNIQUE,
    phone TEXT NOT NULL UNIQUE,
    country_of_residence CHAR(2) NOT NULL,
    company_name TEXT NOT NULL,
    address TEXT NOT NULL,
    password_hash TEXT,
    auth_provider TEXT NOT NULL CHECK (auth_provider IN ('LOCAL', 'GOOGLE')),
    google_subject TEXT UNIQUE,
    status TEXT NOT NULL CHECK (status IN ('PENDING_ACTIVATION', 'ACTIVE')),
    activation_token_hash TEXT UNIQUE,
    activation_expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT provider_account_email_lowercase CHECK (email = lower(email)),
    CONSTRAINT provider_account_activation_pair CHECK (
        (activation_token_hash IS NULL) = (activation_expires_at IS NULL)
    ),
    CONSTRAINT provider_account_login_method CHECK (
        (auth_provider = 'LOCAL' AND password_hash IS NOT NULL AND google_subject IS NULL)
        OR (auth_provider = 'GOOGLE' AND password_hash IS NULL AND google_subject IS NOT NULL
            AND status = 'ACTIVE' AND activation_token_hash IS NULL)
    )
);
