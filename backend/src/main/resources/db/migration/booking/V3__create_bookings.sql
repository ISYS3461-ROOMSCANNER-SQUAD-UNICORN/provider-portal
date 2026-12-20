CREATE TABLE booking (
    id TEXT PRIMARY KEY,
    quote_id TEXT NOT NULL UNIQUE REFERENCES price_quote(id),
    request_id TEXT NOT NULL UNIQUE,
    request_hash TEXT NOT NULL,
    cancel_request_id TEXT,
    cancel_request_hash TEXT,
    customer_id TEXT NOT NULL,
    customer_email TEXT NOT NULL,
    customer_phone TEXT NOT NULL,
    customer_country TEXT NOT NULL,
    provider_id UUID NOT NULL,
    branch_id UUID NOT NULL,
    room_id UUID NOT NULL,
    provider_name TEXT NOT NULL,
    branch_name TEXT NOT NULL,
    branch_address TEXT NOT NULL,
    room_name TEXT NOT NULL,
    check_in DATE NOT NULL,
    check_out DATE NOT NULL,
    room_quantity INTEGER NOT NULL CHECK (room_quantity > 0),
    adults INTEGER NOT NULL CHECK (adults >= 0),
    children INTEGER NOT NULL CHECK (children >= 0),
    total_paid INTEGER NOT NULL CHECK (total_paid >= 0),
    discount_amount INTEGER NOT NULL CHECK (discount_amount >= 0),
    currency CHAR(3) NOT NULL CHECK (currency = 'USD'),
    payment_reference TEXT NOT NULL UNIQUE,
    payer_order_id TEXT NOT NULL,
    payer_paypal_account_id TEXT NOT NULL,
    status TEXT NOT NULL CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED')),
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    cancelled_by TEXT CHECK (cancelled_by IN ('CUSTOMER', 'RECEPTIONIST')),
    cancel_reason TEXT,
    decided_at TIMESTAMPTZ,
    workflow_archived_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT booking_stay CHECK (check_out > check_in),
    CONSTRAINT booking_guests CHECK (room_quantity::BIGINT <= adults::BIGINT + children::BIGINT),
    CONSTRAINT booking_cancel_request_pair CHECK (
        (cancel_request_id IS NULL) = (cancel_request_hash IS NULL)
    )
);

CREATE UNIQUE INDEX booking_cancel_request_idx ON booking(cancel_request_id)
    WHERE cancel_request_id IS NOT NULL;
CREATE INDEX booking_room_stay_idx ON booking(room_id, check_in, check_out)
    WHERE status IN ('PENDING', 'CONFIRMED');
CREATE INDEX booking_provider_workflow_idx ON booking(provider_id, status, created_at DESC)
    WHERE workflow_archived_at IS NULL;
CREATE INDEX booking_customer_idx ON booking(customer_id, created_at DESC);
CREATE INDEX booking_branch_idx ON booking(branch_id);
