CREATE TABLE pms_subscription (
    id UUID PRIMARY KEY,
    provider_id UUID NOT NULL,
    amount INTEGER NOT NULL CHECK (amount >= 0),
    currency CHAR(3) NOT NULL CHECK (currency = 'USD'),
    paypal_order_id TEXT NOT NULL UNIQUE,
    status TEXT NOT NULL CHECK (status IN ('PENDING', 'ACTIVE', 'FAILED')),
    period_start DATE NOT NULL,
    period_end DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pms_subscription_period CHECK (period_end > period_start)
);

CREATE INDEX pms_subscription_provider_period_idx
    ON pms_subscription(provider_id, period_end);
