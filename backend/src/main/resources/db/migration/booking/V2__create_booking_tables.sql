-- Booking owns all four tables (entities-rationale.md sections 5.1-5.4).
-- Run unchanged on both country databases. Main-database IDs intentionally have no FK.
CREATE TABLE booking.price_quote (
    id TEXT PRIMARY KEY CHECK (id ~ '^(US|CA)-[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'),
    customer_id TEXT NOT NULL,
    membership_tier TEXT NOT NULL CHECK (membership_tier IN ('STANDARD', 'PREMIUM')),
    provider_id UUID NOT NULL,
    branch_id UUID NOT NULL,
    room_id UUID NOT NULL,
    check_in DATE NOT NULL,
    check_out DATE NOT NULL CHECK (check_out > check_in),
    room_quantity INTEGER NOT NULL CHECK (room_quantity > 0),
    adults INTEGER NOT NULL CHECK (adults > 0),
    children INTEGER NOT NULL CHECK (children >= 0),
    nightly_price INTEGER NOT NULL CHECK (nightly_price > 0),
    discount_package_id UUID,
    discount_percent INTEGER CHECK (discount_percent BETWEEN 1 AND 100),
    subtotal INTEGER NOT NULL CHECK (subtotal >= 0),
    discount_amount INTEGER NOT NULL CHECK (discount_amount BETWEEN 0 AND subtotal),
    total INTEGER NOT NULL CHECK (total = subtotal - discount_amount),
    currency CHAR(3) NOT NULL CHECK (currency = 'USD'),
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT quote_room_quantity_within_guests CHECK (room_quantity::BIGINT <= adults::BIGINT + children),
    CONSTRAINT quote_discount_pair CHECK ((discount_package_id IS NULL) = (discount_percent IS NULL))
);

CREATE INDEX quote_room_holds ON booking.price_quote (room_id, check_in, check_out)
    WHERE consumed_at IS NULL;

CREATE TABLE booking.booking (
    id TEXT PRIMARY KEY CHECK (id ~ '^(US|CA)-[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'),
    quote_id TEXT NOT NULL UNIQUE REFERENCES booking.price_quote (id),
    request_id TEXT NOT NULL UNIQUE,
    request_hash TEXT NOT NULL,
    cancel_request_id TEXT,
    cancel_request_hash TEXT,
    customer_id TEXT NOT NULL,
    customer_email TEXT NOT NULL,
    customer_phone TEXT NOT NULL,
    customer_country CHAR(2) NOT NULL,
    provider_id UUID NOT NULL,
    branch_id UUID NOT NULL,
    room_id UUID NOT NULL,
    provider_name TEXT NOT NULL,
    branch_name TEXT NOT NULL,
    branch_address TEXT NOT NULL,
    room_name TEXT NOT NULL,
    check_in DATE NOT NULL,
    check_out DATE NOT NULL CHECK (check_out > check_in),
    room_quantity INTEGER NOT NULL CHECK (room_quantity > 0),
    adults INTEGER NOT NULL CHECK (adults > 0),
    children INTEGER NOT NULL CHECK (children >= 0),
    total_paid INTEGER NOT NULL CHECK (total_paid >= 0),
    discount_amount INTEGER NOT NULL CHECK (discount_amount >= 0),
    currency CHAR(3) NOT NULL CHECK (currency = 'USD'),
    payment_reference TEXT NOT NULL UNIQUE,
    payer_order_id TEXT NOT NULL,
    payer_paypal_account_id TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED')),
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    cancelled_by TEXT CHECK (cancelled_by IN ('CUSTOMER', 'RECEPTIONIST')),
    cancel_reason TEXT,
    decided_at TIMESTAMPTZ,
    workflow_archived_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT booking_quote_country CHECK (left(id, 3) = left(quote_id, 3)),
    CONSTRAINT booking_room_quantity_within_guests CHECK (room_quantity::BIGINT <= adults::BIGINT + children),
    CONSTRAINT booking_cancel_request_pair CHECK ((cancel_request_id IS NULL) = (cancel_request_hash IS NULL))
);

CREATE UNIQUE INDEX booking_cancel_request_unique ON booking.booking (cancel_request_id)
    WHERE cancel_request_id IS NOT NULL;
CREATE INDEX booking_workflow ON booking.booking (provider_id, status, created_at DESC)
    WHERE workflow_archived_at IS NULL;
CREATE INDEX booking_room_reservations ON booking.booking (room_id, check_in, check_out)
    WHERE status IN ('PENDING', 'CONFIRMED');

CREATE TABLE booking.return_payout (
    id TEXT PRIMARY KEY CHECK (id ~ '^(US|CA)-[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$'),
    quote_id TEXT NOT NULL REFERENCES booking.price_quote (id),
    booking_id TEXT REFERENCES booking.booking (id),
    payment_reference TEXT NOT NULL,
    attempt_no INTEGER NOT NULL CHECK (attempt_no > 0),
    amount INTEGER NOT NULL CHECK (amount >= 0),
    currency CHAR(3) NOT NULL CHECK (currency = 'USD'),
    payer_paypal_account_id TEXT NOT NULL,
    paypal_batch_id TEXT,
    sent_at TIMESTAMPTZ,
    status TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    failure_cause TEXT,
    version INTEGER NOT NULL DEFAULT 1 CHECK (version > 0),
    reply_code TEXT,
    request_id TEXT,
    request_hash TEXT,
    workflow_archived_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT payout_payment_attempt_unique UNIQUE (payment_reference, attempt_no),
    CONSTRAINT payout_quote_country CHECK (left(id, 3) = left(quote_id, 3)),
    CONSTRAINT payout_booking_country CHECK (booking_id IS NULL OR left(id, 3) = left(booking_id, 3)),
    CONSTRAINT payout_request_pair CHECK ((request_id IS NULL) = (request_hash IS NULL))
);

CREATE UNIQUE INDEX payout_request_unique ON booking.return_payout (request_id)
    WHERE request_id IS NOT NULL;
CREATE INDEX payout_pending ON booking.return_payout (created_at) WHERE status = 'PENDING';

CREATE TABLE booking.outgoing_message (
    id UUID PRIMARY KEY,
    type TEXT NOT NULL CHECK (type IN ('BOOKING_CONFIRMED', 'BOOKING_CANCELLED', 'PAYOUT_UPDATED')),
    quote_id TEXT NOT NULL REFERENCES booking.price_quote (id),
    booking_id TEXT REFERENCES booking.booking (id),
    payload JSONB NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    last_error TEXT,
    sent_at TIMESTAMPTZ,
    flagged BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT notice_booking_country CHECK (booking_id IS NULL OR left(booking_id, 3) = left(quote_id, 3))
);

CREATE INDEX outgoing_message_due ON booking.outgoing_message (next_attempt_at) WHERE sent_at IS NULL;
