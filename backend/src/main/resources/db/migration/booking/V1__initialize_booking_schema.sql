-- The same migration stream runs independently on both country databases.
-- Quotes/bookings/payment records are added by their owners in later migrations.
CREATE SCHEMA IF NOT EXISTS booking;
