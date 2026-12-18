CREATE TABLE outgoing_message (
    id UUID PRIMARY KEY,
    type TEXT NOT NULL CHECK (type IN ('BOOKING_CONFIRMED', 'BOOKING_CANCELLED', 'PAYOUT_UPDATED')),
    quote_id TEXT NOT NULL REFERENCES price_quote(id),
    booking_id TEXT REFERENCES booking(id),
    payload JSONB NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    sent_at TIMESTAMPTZ,
    last_error TEXT,
    flagged BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX outgoing_message_quote_idx ON outgoing_message(quote_id);
CREATE INDEX outgoing_message_booking_idx ON outgoing_message(booking_id);
CREATE INDEX outgoing_message_due_idx ON outgoing_message(next_attempt_at) WHERE sent_at IS NULL;
