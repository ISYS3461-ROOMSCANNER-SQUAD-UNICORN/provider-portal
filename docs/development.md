# Development guide

Naming and code patterns: [coding-conventions.md](coding-conventions.md).

## Toolchain

Use JDK 21, Docker Desktop (Compose included), and Node 24.21.0. Maven 3.9.11 is provided
by backend/mvnw; no global Maven installation is required.

From the repository root:

```sh
nvm install
nvm use
```

On Windows, select the Node version in .nvmrc with your Node version manager and use
backend/mvnw.cmd for native Maven commands. The Compose file is shared across platforms.

## Run the entire stack

Start Docker Desktop and run:

```sh
./scripts/dev.sh
```

The script creates an ignored .env from .env.example if it does not exist, builds both
apps, starts dependencies and waits for health checks. These are local development
credentials. Deployment must inject its own configuration and credentials.

Default addresses:

| Service | Host address |
| --- | --- |
| Frontend, served by Nginx | http://127.0.0.1:8081 |
| Backend health | http://127.0.0.1:8080/actuator/health |
| Country reference API | http://127.0.0.1:8080/api/v1/reference/countries |
| Main PostgreSQL | 127.0.0.1:5432, database roomscanner |
| Booking USA PostgreSQL | 127.0.0.1:5433, database booking_us |
| Booking Canada PostgreSQL | 127.0.0.1:5434, database booking_ca |
| Login Redis | 127.0.0.1:6379 |
| Cache Redis | 127.0.0.1:6380 |
| Email catcher (Mailpit): every email the app sends | http://127.0.0.1:8025 (SMTP on 1025) |
| Photo storage (S3Mock, stands in for Cloudflare R2) | http://127.0.0.1:9090, bucket roomscanner-images |

Their settings are ready in `application-local.yaml` (`spring.mail.*`, `app.storage.*`),
but no code uses them yet. Add `spring-boot-starter-mail` or the AWS S3 client when you
need them. Use path-style S3 calls so the same code works on R2. MinIO is not used:
its image is no longer on Docker Hub.

All published Compose ports bind to loopback. Change host ports in .env if another
project already uses them. Backend container connections use Docker service names,
not those host ports. The stack is named roomscanner-pp and does not manage other projects.

```sh
docker compose ps
./scripts/smoke.sh
docker compose logs -f backend
docker compose down
```

Stopping keeps database volumes. A deliberate local reset is
`docker compose down --volumes`; it deletes this project's local databases, login Redis data and stored photos.
Never use that command against data you want to keep.

If ports changed, pass the URLs to smoke.sh, for example
`./scripts/smoke.sh http://127.0.0.1:8082 http://127.0.0.1:8090 http://127.0.0.1:8026 http://127.0.0.1:9091`
(frontend, backend, email catcher, photo storage).

## Fake Customer Portal

Task #142 supplies a development-only CP matching API contract v0.5 for RATING-01,
RATING-02 and BOOK-04. Set `CP_MOCK_ENABLED=true` in `.env` and run `./scripts/dev.sh`.
The script starts the optional `cp-mock` Docker service and selects its base URL in PP's
shared `CpConnection` configuration. Run `nvm use` and `./scripts/smoke-fake-cp.sh`
to check the three interfaces from the backend container.

The switch defaults to false. To use real CP for staging/demo, leave it false, configure
`CP_BASE_URL=https://<customer-backend-host>/partner/v1`, and rerun `./scripts/dev.sh`.
This also stops a previously enabled fake service. Real authentication credentials
must be provided by the partner-authentication work; no real CP JWT algorithm or
scope value is chosen by this fake. There is no automatic mock fallback.

See [tools/fake-cp/README.md](../tools/fake-cp/README.md) for fixtures, local-only token
generation, curl examples, persistence, limits and tests. Existing PP partner APIs
remain closed. The notice sender (#144) posts booking notices to this fake CP with our signed pass.

### Calling CP with our signed pass

Backend code calls CP through `CpClient` in the platform module. It adds our signed
one-minute pass and turns every failure into `CpUnavailableException` (503 for the browser).
`PP_PRIVATE_KEY` signs the pass; CP checks it with `PP_PUBLIC_KEY`. `./scripts/dev.sh`
adds a local-only pair to `.env`. A deployed backend needs its own private key, and CP
gets only the public key.

### Checking a payment with PayPal

Before a booking is saved, `PayPalCaptureVerifier` asks the PayPal sandbox whether the
customer paid. It signs in with the hotel's own keys from `provider_payment_account`,
reads the order CP sent, and looks for the payment inside it.

| What PayPal says | CP gets |
| --- | --- |
| Not paid, not finished, paid to another hotel, or for another quote | `422 PAYMENT_NOT_VERIFIED` |
| Paid, but the amount or currency is different | `422 PAYMENT_AMOUNT_MISMATCH` |
| No answer, or the hotel's keys are missing or refused | `503 PAYMENT_SERVICE_UNAVAILABLE`. Nothing is saved, so CP sends the same request again |

Hotels' keys are saved encrypted with `PAYPAL_KEYS_SECRET`: 32 random bytes in base64, from
`openssl rand -base64 32`. `./scripts/dev.sh` adds a local-only one to `.env`. A deployed
backend needs its own, the same for every copy. **Never change it once hotels have saved
keys:** the saved keys can't be read without it. Code that saves keys (#168) must use
`PayPalKeyCipher`.

### See the ratings page

Put `CP_MOCK_ENABLED=true` in `.env`, run `./scripts/dev.sh`, log in (see below) and open
http://127.0.0.1:8081/ratings. The fake CP gives every hotel the same example reviews.
Statistics stay in Redis for 10 minutes; comments always come from CP.

### Log in

Register at http://127.0.0.1:8081/register, open the link from the email catcher
(http://127.0.0.1:8025), then log in. The login lasts 15 minutes and is kept in memory only,
so reloading the page logs you out. Five wrong passwords in 60 seconds lock the account for
15 minutes.

Login tokens are encrypted with `AUTH_JWE_KEY`. `./scripts/dev.sh` adds a local-only one to
`.env`. A deployed backend needs its own, from `openssl rand -base64 32`, the same for every
copy. The app doesn't start without it. It also needs `SMTP_HOST`, `MAIL_FROM` and `APP_BASE_URL`
to send activation emails. Changing it logs everyone out.

## Native code editing with hot reload

Use Docker for infrastructure and run the apps on your host. If the full stack is
already running, first stop just the app containers to release their host ports:

```sh
docker compose stop frontend backend
docker compose up -d --wait db-main db-booking-us db-booking-ca redis-login redis-cache mailpit storage
```

Terminal 1, from backend:

```sh
./mvnw -Dspring-boot.run.profiles=local spring-boot:run
```

Terminal 2, from the repository root:

```sh
nvm use
cd frontend
npm ci
npm run dev
```

Open http://127.0.0.1:5173. Vite proxies /api and /actuator/health to the backend.
Frontend changes have hot reload; restart the backend after Java changes.

Spring's local profile reads the ignored root .env. For a custom backend port, also
update API_PROXY_TARGET in .env and restart Vite. VITE_API_BASE_URL is public browser
configuration; never put credentials in VITE_ variables. Production frontend values
are set at image-build time; Nginx's API_UPSTREAM is set at container startup.

## Backend modules and layers

The root Java package is com.roomscanner.provider.

| Business module | Responsibility |
| --- | --- |
| auth | Accounts, activation, login and session security |
| profile | Public provider profile and logo |
| property | Branches, rooms, reference countries and room images |
| discount | Discount packages and room assignments |
| booking | Quotes, holds, reservations and shard routing |
| payment | PayPal integration and PMS payments |
| search | Search responses for CP |
| rating | CP ratings and their cache |
| event | Event recommendations and live messages |

platform is infrastructure wiring, not another business slice.

Expose a module's interfaces and external DTOs in its root package. Keep controllers,
service implementations, entities, repositories and internal DTOs under internal.
The Property module is a complete small example:

```text
CountryController -> PropertyApi -> DefaultPropertyService
                  -> CountryRepository -> main PostgreSQL country table
```

Other modules use PropertyApi rather than its implementation, repository or entity.
Follow the dependency allow-list in each package-info.java. If a dependency needs to
change, review it with the affected owner and update the architecture documentation.

Maven runs Modulith boundary/cycle verification and ArchUnit controller-layer checks.
These checks do not prevent cross-module SQL reads; reviewers must check table ownership.

## Databases and migrations

Each database has its own pool and Flyway initializer:

| Store | Beans | Migration folder |
| --- | --- | --- |
| Main | mainDataSource, mainJdbcTemplate; primary JPA unit | db/migration/main |
| USA bookings | bookingUsDataSource, bookingUsJdbcTemplate, bookingUsTransactionManager | db/migration/booking |
| Canada bookings | bookingCaDataSource, bookingCaJdbcTemplate, bookingCaTransactionManager | db/migration/booking |

Main JPA scanning covers auth, profile, property, discount and payment. Booking data is
not registered in that persistence unit. The primary `transactionManager` remains a JPA
manager for Main; each booking shard has its own JDBC transaction manager.

Main V1 creates country and seeds US/CA service-country data. Main V2 and V4–V16
add the current Main tables and seven shared amenity codes. V3 was removed from this
unmerged change: refresh tokens (S06) and Google columns (S07) are deferred.
Room listings and archives include the combined capacity agreed on 15 Dec; see
[database migrations](database-migrations.md) and [D11](decisions.md#d11-how-available-rooms-is-worked-out).
City seeds agreed with CP, business workflows and the full M2 demo dataset remain
feature work. Booking V1 creates an empty booking schema in each country
database. Booking V2 creates `booking.price_quote`, `booking.booking`, `booking.return_payout`
and `booking.outgoing_message` in both country databases, following entities-rationale.md
sections 5.1-5.4. All four tables belong to Booking, including payouts and notices.
Payment talks to Booking through its public interface when that feature is implemented.

`BookingShardRouter` (Booking's internal repository layer) selects a `BookingDatabase`:
use `forBranchCountry("US" | "CA")` for a new quote/booking, with the country obtained from
Property, or `forId(id)` for an existing quote, booking or payout. Use `newId()` on the
selected database to generate its country-prefixed UUID. Unknown countries and malformed
IDs are rejected; there is no default shard. Background jobs that must look in both databases
use `all()`, as the notice sender does.

Wrap all SQL for one save in `database.write(jdbc -> { ...; return result; })`. Its
transaction manager is paired with that same shard's JdbcTemplate, so a failure rolls
back the entire callback. Use `database.read(...)` for lookups. SQL must qualify domain
tables with `booking.`; creating the schema does not change PostgreSQL's search path.
These are local transactions for one country, not a transaction spanning databases.
The later booking/quote services must perform all related writes inside one callback;
do not perform PayPal or CP calls inside it. HTTP booking endpoints, availability rules,
payment verification and payout jobs are subsequent feature work. The job that sends notices
to CP is built (#144): see [its module report](modules/booking-notice-sender/report.md).

Schema choice for #141: retain the existing `booking` schema on both country databases,
including Booking-owned payout and outgoing-message records used by S5.

Add new versioned migrations; never edit an already-applied migration. Both booking
databases must receive the same booking migration version. Hibernate validates the
main JPA schema instead of silently updating it.

## Redis and security

Inject loginRedisTemplate for login/session state and cacheRedisTemplate for disposable
cached data. They connect to separate Redis instances. Login Redis has persistence and
no eviction; cache Redis has an LRU memory limit. Cache keys and TTLs are owned by each feature.

GET /actuator/health checks all three databases and both Redis connections but does not
publish connection details. GET /api/v1/reference/countries exposes only public reference
data. All other requests, including /partner/v1/**, are denied. Real login/JWE, partner
authentication, access rules and CSRF handling are S1/integration implementation work.
The scaffold supplies no fake login or permissive production fallback.

The country API is internal to the PP website. It does not amend the CP API contract.
Google, PayPal, R2, email and the real CP system are not required to start the scaffold.

## Frontend boundaries

app owns routing and the shell. features owns feature pages, hooks and API services.
shared holds reusable components and the HTTP client. Feature index.js files expose
their public parts. Keep existing HTML mockups under src/shared/mocks as design references.

The overview demonstrates view -> hook -> API service -> backend. It handles loading,
connection errors, retry and cancellation. Other feature routes are clearly marked
workspaces awaiting implementation, not completed business screens. Replace the neutral
shell styling with the team's design guide once agreed.

## Checks and CI

```sh
./scripts/check.sh
```

The script requires Node 24 and a running Docker engine. Backend tests use disposable
Testcontainers databases/Redis, with random ports, not the Compose development data.
The test PostgreSQL container hosts three isolated logical databases; Compose verifies
the equivalent setup on three independent PostgreSQL containers.

CI runs backend verification, frontend lint/tests/build, then builds and smoke-tests
the complete Compose stack. No deployment or image publication is performed by this workflow.
The local check script cleans Maven output first so resources from a previously checked-out
branch (including removed migrations) cannot leak into the current branch's tests.

Troubleshooting:
- Port busy: change only this project's ports in .env; do not stop unrelated projects.
- Database authentication failure after changing .env: an existing PostgreSQL volume keeps
  its original password. Restore that local password, or deliberately reset disposable data.
- API 401/403: only the two reference/health GET routes are currently open.
- npm engine error: run nvm use at the repository root.
- Docker socket unavailable: start Docker Desktop and verify docker info.
- Container app changes not visible: rerun ./scripts/dev.sh to rebuild the images.
