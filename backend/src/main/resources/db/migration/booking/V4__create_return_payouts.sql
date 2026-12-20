CREATE TABLE return_payout (
    id TEXT PRIMARY KEY,
    quote_id TEXT NOT NULL REFERENCES price_quote(id),
    booking_id TEXT REFERENCES booking(id),
    payment_reference TEXT NOT NULL,
    attempt_no INTEGER NOT NULL CHECK (attempt_no > 0),
    amount INTEGER NOT NULL CHECK (amount >= 0),
    currency CHAR(3) NOT NULL CHECK (currency = 'USD'),
    payer_paypal_account_id TEXT NOT NULL,
    paypal_batch_id TEXT,
    sent_at TIMESTAMPTZ,
    status TEXT NOT NULL CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    failure_cause TEXT,
    version INTEGER NOT NULL CHECK (version > 0),
    reply_code TEXT,
    request_id TEXT,
    request_hash TEXT,
    workflow_archived_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (payment_reference, attempt_no),
    CONSTRAINT return_payout_request_pair CHECK (
        (request_id IS NULL) = (request_hash IS NULL)
    )
);

CREATE UNIQUE INDEX return_payout_request_idx ON return_payout(request_id)
    WHERE request_id IS NOT NULL;
CREATE INDEX return_payout_quote_idx ON return_payout(quote_id);
CREATE INDEX return_payout_booking_idx ON return_payout(booking_id);
CREATE INDEX return_payout_pending_idx ON return_payout(created_at) WHERE status = 'PENDING';
