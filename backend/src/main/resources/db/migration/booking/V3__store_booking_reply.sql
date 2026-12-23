-- Replay the original sale even after the property changes or the receptionist acts.
ALTER TABLE booking.booking ADD COLUMN creation_reply JSONB;

-- A rejected capture may have been made in the wrong currency (BOOK-01 rule 1).
ALTER TABLE booking.return_payout DROP CONSTRAINT return_payout_currency_check;
ALTER TABLE booking.return_payout ADD CONSTRAINT return_payout_currency_check
    CHECK (currency = 'USD' OR (reply_code IS NOT DISTINCT FROM 'PAYMENT_AMOUNT_MISMATCH'
           AND booking_id IS NULL AND currency ~ '^[A-Z]{3}$'));
