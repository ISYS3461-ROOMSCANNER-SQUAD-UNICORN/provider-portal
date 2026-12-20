# Database migrations

The migrations implement the Provider Portal ERD and [field-level rationale](entities-rationale.md).
They add schema and fixed reference data; feature owners still implement repositories,
validation, workflows and demo data. The original V1 files are unchanged, so existing
scaffold databases can upgrade without a Flyway checksum repair or a reset.

## Decision from the 15 December 2026 meeting

At about 17:00–23:15, the team discussed guest capacity and chose one integer
`capacity` field on `room_listing` for adults and children together. This supersedes
the 4 December ERD/rationale, which deliberately omitted maximum guests. The current
ERD sources, exported diagrams and rationale include that change. The submitted M1
report and submission exports remain the historical submission, not the current schema.

`capacity` is required and positive, with no guessed default. `archived_room_listing`
keeps the same field so archiving preserves the room's guest limit. The database
checks the field's value. Comparing a booking's guests against the selected room's
capacity belongs to Booking/Property validation because the room and booking are in
different databases. This change does not define a new CP API field or revise the
shared API contract; those details need agreement with CP in the relevant feature work.

## Migration order

Flyway applies numeric versions, independently for each database. One new table is
created per file; referenced tables precede dependent tables.

| Main version | Table |
| --- | --- |
| V1, unchanged | `country`, seeded with US/CA |
| V2 | `provider_account` |
| V3 | `refresh_token` |
| V4 | `provider_profile` |
| V5 | `city` |
| V6 | `branch` |
| V7 | `room_listing` |
| V8 | `room_image` |
| V9 | `amenity`, seeded with the seven agreed codes |
| V10 | `room_amenity` |
| V11 | `archived_room_listing` |
| V12 | `discount_package` |
| V13 | `room_discount` |
| V14 | `provider_payment_account` |
| V15 | `pms_subscription` |
| V16 | `shedlock` |

| Booking version, identical in USA and Canada | Table |
| --- | --- |
| V1, unchanged | Creates the `booking` schema |
| V2 | `price_quote` |
| V3 | `booking` |
| V4 | `return_payout` |
| V5 | `outgoing_message` |

The four booking tables are in `public`, as are the Main tables. The existing V1
schema named `booking` is retained. It is not a separate migration stream or shard.
Each shard has its own database, connection pool and Flyway history.

## SQL representations and boundaries

- UUIDs are supplied by the application. Booking/quote/payout IDs are text carrying
  the `US-`/`CA-` prefix; the Booking owner validates the format and routes by country.
- ERD enums are `TEXT` with `CHECK` constraints, so Java code can use string enums.
  Money is integer cents with `USD` currency; percentages and quantities have range checks.
- Audit, token, quote and event times use `TIMESTAMPTZ`. Updating a row does not
  automatically change `updated_at`; the owning feature writes it. ShedLock uses
  `VARCHAR(64)`, `TIMESTAMP(3)` and `VARCHAR(255)` for its standard JDBC table shape.
- Keep the existing `country.code VARCHAR(2)` and `country.name VARCHAR(100)` from
  V1 for compatibility with the scaffold's JPA entity. `city.country_code` matches it.
- ERD JSON snapshots/payloads use `JSONB`. Archive amenity and image snapshots must be arrays.
- Property owns `search_text`, a `TSVECTOR` with a GIN index. Its feature code builds
  it from the agreed display labels and refreshes it when source data changes.
  No cross-module triggers or unaccent extension are installed by these migrations.
- Real foreign keys only connect tables of the same module. References to Auth from
  Profile/Property/Discount/Payment and to Property from Discount remain plain IDs.
  Booking references to Main and CP cannot be database foreign keys. Feature owners
  enforce those references through module interfaces, as described in rationale §3.
- Booking/quote/request/payment uniqueness and partial indexes for cancellation and
  refused-booking request IDs protect retries. Payout attempts are unique by
  `(payment_reference, attempt_no)`. A payout and notice can exist without a booking,
  but each must reference a quote. Paired request IDs/hashes must be set together.
- Status transitions, per-room advisory locking, quote consumption, payout version
  changes, payment verification and saving outbox notices in the same transaction
  remain application responsibilities. Schema constraints alone do not implement them.

The city names/IDs/time zones must be agreed with CP before adding a separate seed
migration. This change does not invent that list or create business/demo accounts.

## Verification

From `backend`, run `./mvnw -B -ntp verify` with Docker running. Tests use disposable
PostgreSQL 16/Redis containers rather than the development databases.

`DatabaseMigrationTests` upgrades all three databases from the original V1, checks
unchanged V1 checksums, validates and reruns Flyway without pending migrations, compares
the two shard schemas and exercises capacity, identity/booking/payout uniqueness,
module boundaries, shard isolation and payouts/notices with no booking.
