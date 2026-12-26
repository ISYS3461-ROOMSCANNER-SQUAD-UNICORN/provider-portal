-- Auth owns the account: this cross-module reference deliberately has no FK.
CREATE TABLE provider_profile (
    provider_id UUID PRIMARY KEY,
    category TEXT NOT NULL CHECK (category IN ('RESORT', 'HOTEL', 'MOTEL_HOSTEL', 'HOMESTAY')),
    description TEXT,
    logo_path TEXT,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
