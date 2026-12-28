# S4 Booking: Data Model

S4 covers quotes/holds, booking creation, duplicates, approval, workflow lists, sharding and redundancy (M1-D01, M1-P01). Names match the [ER diagram](../diagrams/entities-erd.drawio.png).

## Tables and design choices

**`price_quote`** (Booking module; SRS §2.6.1–2.6.2, PP-BOOK-S01/S02; §2.8.1, PP-DISCOUNT-S02) stores customer/membership, room, dates, quantities and the fixed price/discount snapshot (D03), using integer cents plus `currency` (E10). `expires_at` is creation time plus 15 minutes; a live hold has no `consumed_at` and a future `expires_at` (D04). `booking.quote_id` references it. `provider_id`, `branch_id`, `room_id` and `discount_package_id` identify main-database records without foreign keys; `customer_id` identifies CP's customer. We chose the booking shard over Redis so holds and bookings share transaction locking and expired quotes remain auditable (E06).

**`booking`** (Booking module; SRS §2.6.1–2.6.2, PP-BOOK-S01/S02, PP-MONEY-M01/M03; §2.4.2, PP-ROOM-M02) stores the authoritative reservation after Payment verifies successful payment. `quote_id` references `price_quote`; `return_payout` and `outgoing_message` reference it through `booking_id`. It preserves contact/stay details, quantities, amounts and `payment_reference`. `provider_name`, `branch_name`, `branch_address` and `room_name` are snapshots: cross-database foreign keys are unavailable, and room renaming/archiving must not rewrite a sale. Receptionist approval changes `status` from `PENDING` to `CONFIRMED` without another charge. We chose separate booking/payout states over combined statuses (E07). Lists use `status` and `created_at`, newest pending first. `workflow_archived_at` hides records without deleting, cancelling or releasing reservations; moving records to another table was rejected (E11).

**`shedlock`** (Common infrastructure; main database; SRS §2.6.3, PP-BOOK-U01; stretch S04) makes sure each payout job runs on one of the two backend copies at a time. The notice sender does not use it: it holds each notice row instead (#144). Primary key `name` identifies the job; `lock_until` records its lease; `locked_at`/`locked_by` identify the holder. There are no business-table foreign keys. Only the holder runs the job while its lease is valid; expiry permits recovery after a crash. We chose PostgreSQL over Redis locks to avoid depending on cache availability.

## Placement and routing

The Booking data layer places quotes/bookings in separate USA or Canada databases by branch country, then routes IDs by their `US-` or `CA-` UUID prefix (D27, BE-M07, A03, E09). Branch country is stable, avoiding migration. We rejected provider sharding (routing lookup and uneven distribution) and customer sharding (receptionist lists/availability hit every shard). Cross-country lists query both databases and merge results.

## Integrity and duplicate handling

- Within each booking database, unique `booking.quote_id`, `booking.request_id` and `booking.payment_reference` enforce one booking per quote, request and payment. The foreign key ensures the quote exists.
- The service compares `request_hash`: the same `request_id` with identical content returns the original booking; different content returns `409` (D19). The hash comparison is application logic; uniqueness is enforced by the database.
- Quote creation takes a PostgreSQL transaction-scoped advisory lock on `room_id` before counting overlapping `PENDING`/`CONFIRMED` bookings and live holds (D11). Checkout day is excluded. A new quote replaces the same customer's earlier unused hold for that room under this lock. Pending bookings never automatically expire; only holds do. Requested `room_quantity` must not exceed `adults + children` (PP-BOOK-S02).
- Quote consumption and booking creation are atomic in the same shard. Booking changes and their `outgoing_message` notices are saved in the same transaction (rationale §7).

Sources: [PP SRS](../ProviderPortalSRS_v1.0.pdf) §§2.4, 2.6, 2.8; [rationale](../entities-rationale.md) §§2–3, 4.16 (`shedlock`; numbered 4.15 in #69), 5.1–5.2, 7–8; [architecture](../entities-architecture.md) E06–E11, A03; [decisions](../decisions.md) D03, D04, D11, D19, D27.

Session check: [#44](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/provider-portal/issues/44) was reviewed on 2026-11-27. Its comments propose renaming `room_id` to `room_listing_id` and adding `RoomAvailability`; no acceptance was recorded at that check. This report retains the current rationale/ER model and must incorporate any subsequently agreed changes before final approval.
