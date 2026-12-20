CREATE TABLE branch (
    id UUID PRIMARY KEY,
    provider_id UUID NOT NULL,
    name TEXT NOT NULL,
    address TEXT NOT NULL,
    city_id UUID NOT NULL REFERENCES city(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- provider_id is an indexed ID only; Auth owns provider_account.
CREATE INDEX branch_provider_idx ON branch(provider_id);
CREATE INDEX branch_city_idx ON branch(city_id);
