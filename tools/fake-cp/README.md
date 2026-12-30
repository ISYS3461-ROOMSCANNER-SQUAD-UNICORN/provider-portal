# Fake Customer Portal (#142)

Development-only HTTP stand-in for CP. No packages to install: it uses the Node version
pinned in the repository's `.nvmrc` and Node's HTTP, crypto and test modules.

## Contract and fixtures

Source: [api-contract v0.5](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/api-contract/blob/f7aaac0d0e94913e1e6fafc8f9d28eb171b3af20/README.md),
sections 3.3, 3.5, 3.7, 5.7, 5.9 and 5.9a. The checked-in JSON fixtures were copied
from that commit. The contract repository is not needed to run this service or CI.

| Route | Behavior |
| --- | --- |
| `GET /partner/v1/providers/{providerId}/ratings` | RATING-01, including flags, limit, comment cursor and nullable values |
| `POST /partner/v1/rating-summaries/batch` | RATING-02, 1-50 distinct IDs |
| `POST /partner/v1/booking-outcomes` | BOOK-04, booking and booking-less payout outcomes |
| `GET /healthz` | Local Docker health check; no partner data |

`provider-13` returns the no-reviews case. Every other provider ID returns the contract's
rating example, so any hotel you log in as has reviews to show. Ratings are fixed fixtures: no figure is derived from
another figure. The example contains one comment; pagination also works for larger
fixtures. Cursor values are opaque to callers.

BOOK-04 requires the contract's fields, including explicit nulls. It acknowledges only
after saving to the named `cp-mock-data` volume. Repeated `eventId` returns the same
acknowledgment without applying its payload again. Booking snapshots keep the highest
version per booking ID; booking-less payouts keep the highest version per payment
reference, across attempts. A late `updatedAt` does not override a higher version.
Writes are serialized and use a synced temporary file plus atomic rename. The store
survives container restarts. This small file store is only for the fake CP, not a
production implementation of CP's booking/cache/notification system.

## Enable and call it

Set `CP_MOCK_ENABLED=true` in the root `.env`, then run:

```sh
./scripts/dev.sh
nvm use
./scripts/smoke-fake-cp.sh
```

That one setting starts the `cp-mock` Compose profile and selects the fake target for
PP's `CpConnection` configuration. Docker PP uses `http://cp-mock:8091/partner/v1`;
a native PP process uses `http://127.0.0.1:${CP_MOCK_PORT:-8091}/partner/v1`.
The host port defaults to 8091 and binds to loopback only.

To try the API from your terminal:

```sh
token=$(docker compose --profile fake-cp exec -T cp-mock node token.mjs)
curl -H "Authorization: Bearer $token" \
  http://127.0.0.1:8091/partner/v1/providers/provider-12/ratings
curl -H "Authorization: Bearer $token" -H 'Content-Type: application/json' \
  --data-binary @tools/fake-cp/fixtures/rating-batch-request.json \
  http://127.0.0.1:8091/partner/v1/rating-summaries/batch
curl -H "Authorization: Bearer $token" -H 'Content-Type: application/json' \
  --data-binary @tools/fake-cp/fixtures/booking-outcome.json \
  http://127.0.0.1:8091/partner/v1/booking-outcomes
```

The token expires after one minute; run the helper again if it expires. Use the configured
`CP_MOCK_PORT` in these URLs if it differs from 8091. `smoke-fake-cp.sh` calls the fake CP
from inside the backend container, so it also checks container DNS and HTTP reachability.

## Local authentication

The fake verifies an asymmetric JWT signature, expiry, `iss=PP_SERVICE`, `aud=CP_SERVICE`
and PP permission. The **fake-only convention** is RS256 and `scope=PP_SERVICE`.
The contract does not yet choose an algorithm or exact permission strings for real CP.

On first startup the fake generates a development signing key in its Docker volume;
`token.mjs` uses that key to produce test PP tokens. It also accepts passes from the PP
backend, checked with `PP_PUBLIC_KEY` from `.env`. No private key is checked into Git,
returned by HTTP, or copied into PP. Missing/invalid/expired tokens receive 401; valid
tokens without PP permission receive 403. The stub does not change PP's inbound security.
PP's own signing lives in the backend (`CpClient`); swapping real keys with CP belongs to
the partner-integration work.

## Disable for staging/demo

Set `CP_MOCK_ENABLED=false`, supply the real CP's `/partner/v1` URL in `CP_BASE_URL`,
then rerun `./scripts/dev.sh`. The script stops a previously running fake CP and
recreates PP with real mode selected. There is no automatic fallback to the fake if
real CP fails. If no real URL is configured, the scaffold still starts, and calling
`CpConnection.requireBaseUrl()` reports the missing configuration.

Outside Spring's `local` or `test` profiles, enabling the fake target fails startup.
The fake process also refuses startup unless the switch is exactly `true`.
Keep the switch false for the real integration demo (A19).

Stop the entire local stack, including the optional service, with:

```sh
docker compose --profile fake-cp down
```

This keeps the named volumes. There is no reset/delete HTTP endpoint for the fake.

## Verification

```sh
nvm use
node --test tools/fake-cp/*.test.mjs
./scripts/check.sh
```

Tests cover contract example responses, no-review/null cases, flags/pagination, invalid
input, JWT rejection, all BOOK-04 event types, duplicate/out-of-order/concurrent delivery,
and restart persistence. CI also starts the full stack with the switch off, enables it,
runs the fake smoke test, then switches off and verifies the fake is stopped.

If another branch's development database has newer migrations, use a separate Compose
project and unused host ports for this branch rather than changing applied migrations.
