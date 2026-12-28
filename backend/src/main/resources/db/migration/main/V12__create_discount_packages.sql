CREATE TABLE discount_package (
    id UUID PRIMARY KEY,
    provider_id UUID NOT NULL,
    name TEXT NOT NULL,
    percent INTEGER NOT NULL CHECK (percent BETWEEN 1 AND 100),
    status TEXT NOT NULL CHECK (status IN ('ACTIVE', 'CANCELLED')),
    cancelled_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX discount_package_provider_idx ON discount_package(provider_id);
