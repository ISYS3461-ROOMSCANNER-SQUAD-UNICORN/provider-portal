# Database migrations

The migrations implement the current Provider Portal schema from the ERD and
[field-level rationale](entities-rationale.md), with S06/S07 deferred.
They add schema and fixed reference data; feature owners still implement repositories,
validation, workflows and demo data. The original V1 files are unchanged, so existing
scaffold databases can upgrade without a Flyway checksum repair or a reset. Booking V2
from [#146](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/provider-portal/pull/146)
is also retained unchanged. This change adds 14 Main migrations and no Booking migrations.

## Decision from the 15 December 2026 meeting

At about 17:00–23:15, the team discussed guest capacity and chose one integer
`capacity` field on `room_listing` for adults and children together. This supersedes
the 4 December ERD/rationale, which deliberately omitted maximum guests. The decision
and contract impact are recorded in [D11](decisions.md#d11-how-available-rooms-is-worked-out). The current
ERD sources, exported diagrams and rationale include that change. The submitted M1
report and submission exports remain the historical submission, not the current schema.

`capacity` is required and positive, with no guessed default. `archived_room_listing`
keeps the same field so archiving preserves the room's guest limit. The database
checks the field's value. Comparing a booking's guests against the selected room's
capacity belongs to Booking/Property validation because the room and booking are in
different databases. This schema change does not change an endpoint, request, response
or API validation behavior, so it does not revise the shared API contract. Before
enforcing capacity, PP and CP must agree and document the multi-room capacity rule and
validation/error behavior. Any new CP response field also needs that agreement.

## Migration order

Flyway applies numeric versions independently for each database. Main creates one new
table per file; referenced tables precede dependent tables. Version gaps are allowed:
Main V3's proposed refresh-token migration was removed before merge. S06/S07 will use
new versions when implemented; existing migrations must not be edited to add them.

| Main version | Table |
| --- | --- |
| V1, unchanged | `country`, seeded with US/CA |
| V2 | `provider_account` |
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
| V2, unchanged from #146 | `price_quote`, `booking`, `return_payout`, `outgoing_message` |

The four booking tables are in schema `booking`; every Booking query must qualify
them with `booking.`. Main tables are in `public`. Each shard has its own database,
connection pool and Flyway history. Do not create a second copy of the Booking tables
in `public`, renumber #146's V2, or repair its checksum.

Only V1 and Booking V2 are shared baselines. Databases that applied an earlier draft of
this unmerged PR are not an upgrade baseline: Main V2 changed and the draft refresh-token
and public Booking migrations were removed. Use a fresh disposable database to test
the revised draft; do not run checksum repair against shared data.

## SQL representations and boundaries

- UUIDs are supplied by the application. Booking/quote/payout IDs are text carrying
  the `US-`/`CA-` UUID prefix, checked by Booking V2; the Booking router selects the country.
- Local accounts require `password_hash`. `refresh_token`, `auth_provider` and
  `google_subject` are deferred to S06/S07 rather than created ahead of their features.
- ERD enums are `TEXT` with `CHECK` constraints, so Java code can use string enums.
  Money is integer cents with `USD` currency; percentages and quantities have range checks.
- Audit, token, quote and event times use `TIMESTAMPTZ`. Updating a row does not
  automatically change `updated_at`; the owning feature writes it. ShedLock uses
  `VARCHAR(64)`, `TIMESTAMP(3)` and `VARCHAR(255)` for its standard JDBC table shape.
- Keep the existing `country.code VARCHAR(2)` and `country.name VARCHAR(100)` from
  V1 for compatibility with the scaffold's JPA entity. `city.country_code` matches it.
- City names are unique per country, ignoring case, through the unique index on
  `(country_code, lower(name))`. The same name in different countries is allowed.
- Quotes and bookings require `adults > 0`, `children >= 0` and positive room quantity,
  matching contract §5.3a. These constraints already exist in the retained Booking V2.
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

`DatabaseMigrationTests` starts all three databases at the original V1, then also checks
the already-applied Booking V2 baseline with a stored quote on each shard. It checks
unchanged baseline checksums and preserved quote data, validates and reruns Flyway
without pending migrations, compares shard schemas, and exercises capacity, city and
identity/booking/payout uniqueness, adult/child bounds, module boundaries, shard
isolation and payouts/notices with no booking. Migration checks use discovered pending
migrations and validation instead of a fixed count of files.
