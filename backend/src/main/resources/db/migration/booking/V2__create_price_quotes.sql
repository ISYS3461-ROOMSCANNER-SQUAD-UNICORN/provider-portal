-- These public tables are migrated independently in booking_us and booking_ca.
-- References to Main and CP are IDs only; there are no cross-database FKs.
CREATE TABLE price_quote (
    id TEXT PRIMARY KEY,
    customer_id TEXT NOT NULL,
    membership_tier TEXT NOT NULL CHECK (membership_tier IN ('STANDARD', 'PREMIUM')),
    provider_id UUID NOT NULL,
    branch_id UUID NOT NULL,
    room_id UUID NOT NULL,
    check_in DATE NOT NULL,
    check_out DATE NOT NULL,
    room_quantity INTEGER NOT NULL CHECK (room_quantity > 0),
    adults INTEGER NOT NULL CHECK (adults >= 0),
    children INTEGER NOT NULL CHECK (children >= 0),
    nightly_price INTEGER NOT NULL CHECK (nightly_price >= 0),
    discount_package_id UUID,
    discount_percent INTEGER CHECK (discount_percent BETWEEN 1 AND 100),
    subtotal INTEGER NOT NULL CHECK (subtotal >= 0),
    discount_amount INTEGER NOT NULL CHECK (discount_amount >= 0),
    total INTEGER NOT NULL CHECK (total >= 0),
    currency CHAR(3) NOT NULL CHECK (currency = 'USD'),
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT price_quote_stay CHECK (check_out > check_in),
    CONSTRAINT price_quote_guests CHECK (room_quantity::BIGINT <= adults::BIGINT + children::BIGINT),
    CONSTRAINT price_quote_discount_pair CHECK (
        (discount_package_id IS NULL) = (discount_percent IS NULL)
    ),
    CONSTRAINT price_quote_total CHECK (total::BIGINT = subtotal::BIGINT - discount_amount::BIGINT)
);

CREATE INDEX price_quote_live_holds_idx ON price_quote(room_id, check_in, check_out, expires_at)
    WHERE consumed_at IS NULL;
CREATE INDEX price_quote_customer_room_idx ON price_quote(customer_id, room_id);
CREATE INDEX price_quote_provider_idx ON price_quote(provider_id);
CREATE INDEX price_quote_branch_idx ON price_quote(branch_id);
