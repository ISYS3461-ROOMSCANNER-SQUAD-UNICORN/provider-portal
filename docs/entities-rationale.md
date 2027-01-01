# Provider Portal: Entities Rationale

**Team:** Provider Portal (PP)
**Backend:** modular monolith (Spring Boot 3 + Spring Modulith, PostgreSQL, Redis)
**Prepared:** 26 Nov 2026. **Updated:** 21 Dec 2026 (migration review fixes; 15 Dec team capacity decision).
**Status:** Field-level reasons for the data model. The ER diagrams and migrations now include the combined room capacity agreed on 15 Dec, recorded in [D11](decisions.md#d11-how-available-rooms-is-worked-out). The submitted Milestone 1 design report remains the 4 Dec snapshot; its omission of maximum guests is superseded by that decision. Implementation details and migration order are in [database-migrations.md](database-migrations.md).

**Built from:**

- `ProviderPortalSRS_v1.0.pdf`, `CommonRequirements_v1.0.pdf`, `CustomerPortalSRS_v1.0.pdf`
- [decisions.md](decisions.md) (D01–D31)
- [entities-architecture.md](entities-architecture.md) (E01–E11, A01–A19)
- [stretch-goals.md](stretch-goals.md)
- [api-contract-conflicts.md](api-contract-conflicts.md)
- [plans/reports/review-261204-0308-architecture-changes.md](plans/reports/review-261204-0308-architecture-changes.md) (4 Dec)

**Stretch goals that touch the data model:**

| Stretch goal | Effect on data |
|---|---|
| S04 Backup booking backend | Backend must hold no state. Adds `shedlock`. |
| S06 Refresh tokens | Adds `refresh_token`. |
| S07 Google sign-in | Adds `auth_provider`, `google_subject`; `password_hash` becomes optional. |
| S02, S03 | No effect on data. |
| S08 PayPal webhook, S09 live receptionist updates | **Dropped 4 Dec.** Payout results come from status checks (§5.3); S09 is not Medium and has the two-instance push problem. |

**Current migration scope:** S06 and S07 remain planned stretch design in this document
and the ER diagrams. The current database does not create `refresh_token`, `auth_provider`
or `google_subject`; local accounts require `password_hash`. S06/S07 must add their
schema with new migrations when those features are implemented. The optional password
and Google rules in §4.3 describe that later S07 schema, not the current local-only schema.

**How to read each entity:**

- **Why it exists:** the requirement that forces it. No requirement, no table.
- **Fields:** every field with the reason it is there and its source.
- **Buys / Costs:** what we gain and what we pay.
- **Rejected:** the alternatives and why they lost.

---

## 1. The Rules We Design By

These eight rules explain most of the choices below. Use them in the interview.

| # | Rule | Why |
|---|---|---|
| R1 | **No requirement, no table. No reason, no field.** | Data-model completeness is assessed (M1-D01), and so is being able to justify it. Unexplained fields are a liability. |
| R2 | **Each table has exactly one owning module.** Other modules ask the owner; they never read its tables. | BE-M01 (bounded context), BE-M03/M04 (external service API). |
| R3 | **Data that must change together lives in the same database.** | One database transaction is the only cheap way to make "all or nothing" true. Across two databases it is not possible without heavy machinery. |
| R4 | **A booking is a record of what was sold.** It copies the facts at the time of sale. The sold facts never change; only status fields do. | PP-ROOM-S04 (keep references after room deletion), PP-DISCOUNT-S02 (effect of policy changes on existing bookings). |
| R5 | **We store what CP owns as an ID only.** | INT intro: respect each subsystem's authoritative data. PP-RATING-S01: do not recalculate CP's results. |
| R6 | **Short-lived things go in Redis; things we must be able to explain later go in PostgreSQL.** | PP-LOGIN-M04, BE-M08. A hold that vanished cannot be explained to a customer. |
| R7 | **Fixed lists are tables or enums, never free text.** | PP-ROOM-M01 (fixed classifications), D09 (shared codes). |
| R8 | **The backend keeps nothing in memory between requests.** | S04: two backend instances must be interchangeable. |

---

## 2. Where Data Lives

| Store | Holds | Why separate |
|---|---|---|
| **Main database** (PostgreSQL) | Accounts, profiles, places, branches, rooms, amenities, discounts, providers' PayPal keys (encrypted), PMS subscription, job locks | Read-heavy, small, needed by search. One copy. |
| **Booking database: USA** (PostgreSQL) | Quotes, bookings, return payouts and outgoing notices for branches in the USA | BE-M07: shard the Primary Resource. D27: split by branch country. |
| **Booking database: Canada** (PostgreSQL) | Same tables, for branches in Canada | Same. |
| **Redis: login** (dedicated) | Token revocation list, failed-login counters, lockouts, Google sign-in state (§2.1) | PP-LOGIN-M04 says "dedicated Redis instance". |
| **Redis: cache** | Rating summaries and statistics from CP, kept 10 minutes (§2.1) | BE-M08, D13, D28. Flushing it must never log anyone out. |
| **File store: Cloudflare R2** (outside service) | Logo and room image files | A09 (updated 29 Nov). The database stores only the file's key. Both backend instances share it, and the website and CP load images from it by public link. S3Mock stands in for it in development. |

**Why the shard key is the branch's country (D27, reasons revised 4 Dec):**

- **Correctness first:** all bookings and holds of one room must be in one database, so "is it free?" is counted and the hold saved in one transaction under one lock (R3, §7). That rules out sharding by customer.
- A booking always belongs to exactly one branch, and a branch never changes country. So the key never changes and no booking ever has to move. A new country is a new database; no existing data moves.
- Every booking request already carries the room, so we know the country before touching a booking database.
- The ID prefix (`US-…`, `CA-…`) tells us the database with no lookup (E09).
- **Cost:** uneven size (the USA database will be busier). The receptionist's list asks only the countries where the provider has branches (from Property), usually one database; a customer's list asks both and merges.
- **Rejected: by provider (hashed).** Also keeps a room's bookings together, but adding a database reshuffles existing data.
- **Rejected: by customer.** Two customers booking the same room would sit in different databases, so availability could not be counted under one lock.

### 2.1 Redis Keys

Redis holds what is short-lived, checked often, or safe to lose (R6). It is not on the ER diagram, so this is its schema. Keys are named `area:id`.

**Redis: login** (dedicated, PP-LOGIN-M04). Owned by Auth.

| Key | Value | Expires | Written by / when | Read by / when | Why |
|---|---|---|---|---|---|
| `revoked:{tokenId}` | `1` | When the access token would have expired (at most 15 min) | Auth, on logout | Auth, on **every** logged-in request | The **revocation list**. Access tokens are not stored (§4.5), so a logged-out one can only be stopped by listing it. PP-LOGIN-M03/M04. |
| `login-fail:{accountId}` | Sorted set of failure times | 60 s after the latest failure | Auth, on each wrong password: drop entries older than 60 s, add this one | Auth, on each wrong password | PP-LOGIN-M02: 5 failures in 60 seconds. A true sliding window: any 60 seconds, not a fixed block that resets. Keyed by **account**, so email and phone attempts add up together. Failures for an email or phone with no account are not counted. |
| `lockout:{accountId}` | `1` | 15 min | Auth, when 5 failures are left in `login-fail` after the update | Auth, before checking the password | PP-LOGIN-M02 asks us to document the lockout length and recovery: the account unlocks by itself when the key expires. |
| `oauth-state:{state}` | Where to return after Google sign-in | 10 min | Auth, when sending the user to Google | Auth, when Google sends the user back | Google sign-in (S07) must check that the reply matches a request we started. Kept here, not in the backend's memory, so either backend instance can finish the sign-in (R8, S04). |

**Redis: cache.** Holds ratings (owned by Rating) and search results (owned by Search, #182).

| Key | Value | Expires | Written by / when | Read by / when | Why |
|---|---|---|---|---|---|
| `rating:{providerId}` | Overall rating and review count (JSON) | 10 min | Rating, after one batch request to CP (RATING-02) for every provider it didn't have | Event, through Rating, to rank providers. Nothing in search reads it (search results carry no ratings; lecturer, 30 Nov) | BE-M08, D13, D28. An event top-two needs ratings for many providers; asking CP once per provider would be slow. Providers with no reviews are cached too (`null`, 0), so we don't keep asking. |
| `rating-stats:{providerId}` | Full statistics for the receptionist's ratings page (JSON) | 10 min | Rating, after RATING-01 | Rating, when the ratings page opens | Same reason. PP-RATING-S01/M01 need no real-time updates, so 10 minutes old is acceptable. |
| `search:version:{country}:{city}` | Random text | 1 hour | Search, on the first search in a city | Search, on every search. Deleted when a room, booking or branch in the city changes, which hides all its pages at once | D28, #182. |
| `search:page:{version}:{hash of the filters}` | One page of SEARCH-01 results (JSON) | 1 min | Search, after reading the database | Search, when CP repeats the same search | BE-M08, D28, #182. |

**No live messages between backend instances (4 Dec).** CP sends each event request (EVENT-01) down the STOMP connection it already holds, and the copy holding that connection replies (EVENT-02) to CP's own queue on that same connection. Nothing is relayed between copies, so Redis carries no publish/subscribe channels. S09 (live receptionist updates) is dropped.

**How the two instances are set up differently:**

| | Redis: login | Redis: cache |
|---|---|---|
| **When full** | No eviction: never drops keys, refuses new writes instead. Dropping a `revoked:` key would bring a logged-out token back to life. | Drops the least recently used keys. Losing a cached rating only costs one more call to CP. |
| **Saved to disk** | Yes (append-only file), so a restart keeps the revocation list and lockouts. | No disk. It can be rebuilt from CP, so an empty cache after a restart is fine. |
| **If it is down** | Logins are refused with "temporarily unavailable" (503). Until log out is built (#167) there is no revocation list, so people already logged in keep working. After that, their requests are refused too: we cannot check the list, so we do not guess. Wrong passwords still get the normal "wrong details" error when it is up. | Search reads the database instead. Event ranks providers with no cached rating last. |

- **Buys:** each key has one owner, one job and an expiry, so nothing in Redis needs cleaning up by hand. The revocation list is checked in memory on every request, which is fast.
- **Costs:** Redis: login is a single point of failure for logging in. That is the price of checking every token (PP-LOGIN-M03/M04); a second copy is out of scope at Medium.
- **Ratings are not invalidated on change:** CP does not tell us when ratings change (no real-time requirement), so cached ratings simply expire after 10 minutes. This is the "expiry or invalidation behaviour" BE-M08 asks us to state.
- **Search results can be up to 1 minute old** (D28, #182). A quote hold that runs out clears nothing, so its rooms can come back up to a minute late. BOOK-00 always checks the real numbers, so an old page can never cause a double booking.
- **Not in Redis, on purpose:** refresh tokens (PostgreSQL, §4.5: a flush would sign everyone out) and quote holds (PostgreSQL, §5.1: must be locked together with bookings).

---

## 3. Module Ownership

Each table has one owner (R2). Other modules call the owner's external service interface.

| Module | Owns | Database |
|---|---|---|
| **Auth** | `provider_account`, `refresh_token` | Main |
| **Profile** | `provider_profile` | Main |
| **Property** | `country`, `city`, `branch`, `room_listing`, `room_image`, `amenity`, `room_amenity`, `archived_room_listing` | Main |
| **Discount** | `discount_package`, `room_discount` | Main |
| **Booking** | `price_quote`, `booking`, `return_payout`, `outgoing_message` | Booking shards |
| **Payment** | `provider_payment_account`, `pms_subscription` | Main |
| **Search** | Nothing. Reads through Property, Profile, Discount and Booking (for availability). No ratings: CP adds them to its own results (lecturer, 30 Nov). | n/a |
| **Rating** | Nothing in PostgreSQL. Owns the rating cache. | Redis: cache |
| **Event** | Nothing. Reads branches and rooms through Property, only rooms with `provider_bookable = true`, the same as Search. | n/a |
| *Common* | `shedlock` | Main |

**Three ownership choices worth defending:**

- **`return_payout` belongs to Booking, not Payment.** It must be written in the same transaction as the booking's cancellation (R3), and only Booking's data layer knows about shards (A03). Payment is the PayPal gateway and the only holder of provider keys: Booking's payout job asks it to "send" and "what is the status?" and gets the answer back directly. Payment never calls Booking.
- **Discount stays its own module (team review, 27 Nov).** We considered removing it: the room-to-package link would move to Property and `discount_package` to Booking. It would save one call (`getActiveDiscount(roomId)`), but:
  - a package belongs to the provider, and a provider can have branches in both countries, so there is no single booking database to hold it;
  - Property would point at a Booking table while Booking already reads Property, a loop between modules that the Spring Modulith check rejects (BE-M03/M04);
  - discounts are their own SRS feature group (2.8), and BE-M01 asks for a module per feature group.
- **`room_discount` belongs to Discount, not Property.** "Which package applies to which room" is a discount fact (PP-DISCOUNT-S01). Putting a `discount_package_id` column on the room would make Property's table carry Discount's data.
- **Search owns no tables.** It would otherwise need a second copy of room data to keep in step.

**Provider facts other modules read:** the company name and joined date reach Search, Event and Booking through Profile's public profile interface; Profile reads them from Auth's account summary. Booking reads the provider name from Profile for its record of sale (§5.2).

**Database links across modules (changed 4 Dec):** foreign keys only between tables of the same module. A reference to another module's table is a plain ID column with an index and no foreign key. In the main database these are:

| Column | Points at (owner) |
|---|---|
| `branch.provider_id` | `provider_account` (Auth) |
| `provider_profile.provider_id` (also its key) | `provider_account` (Auth) |
| `room_discount.room_id` (also its key) | `room_listing` (Property) |
| `discount_package.provider_id` | `provider_account` (Auth) |
| `provider_payment_account.provider_id` (also its key), `pms_subscription.provider_id` | `provider_account` (Auth) |

- **Why:** the owning module alone writes its tables (R2). Example: archiving a room deletes its `room_listing` row; Discount listens for "room archived" and removes its own `room_discount` row. A foreign key would block Property's delete, and `ON DELETE CASCADE` would let Property delete Discount's rows.
- **Buys:** each module can change, test and later move its tables alone; the database agrees with the module boundaries.
- **Costs:** the database no longer stops an ID pointing at nothing. A provider ID needs no check: it comes from the receptionist's verified token. Accounts are never deleted, so provider IDs stay valid.
- Between the main database and the booking databases no foreign key is possible anyway, so those references are plain IDs plus copied facts (R4).

---

## 4. Main Database Entities

### 4.1 `country`

**Why it exists:** PP-ROOM-S01 needs branch country limited to our sub-region. D01 fixes the service countries as USA and Canada. The table holds only the countries we serve, seeded: `US`, `CA`.

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `code` | char(2), key | ISO code (`US`, `CA`). Stable, short, shared with CP. Also the booking ID prefix. | D09, E09 |
| `name` | text | Display. | PP-ROOM-S01 |

- **Buys:** a branch can only be in a country we serve (through its city); search and bookings route by it.
- **Costs:** two seeded rows; a new service country is one row plus its cities and booking database.
- **Country of residence is not here.** It is any ISO 3166 code, checked in Auth against Java's built-in list (§4.3), so Auth depends on nothing in Property.
- **Phone is not here.** Auth validates it with Google's libphonenumber and stores it in E.164 (`+`, dialing code, then fewer than 13 digits; PP-REG-M03). Phone login normalises the same way, so both compare the same string.
- **Dropped (round 3): `dial_code` and `is_service_country`.** Both service countries use +1, so a dialing code distinguishes nothing; and the table now holds only service countries, so the flag would always be true.
- **Rejected: an enum in code.** Cities link to this table with a foreign key, and adding a country should be data, not a code release.
- **Note:** country of residence, phone dialing code and branch country are three independent things (PP-REG-S04). Nothing in the model derives one from another.

### 4.2 `city`

**Why it exists:** PP-ROOM-S01 (branch city in the sub-region); PP-SEARCH-S01 (search by city); PP-EVENT-S02 (top two in the event's city). City names must match CP's or search and events return nothing (E02).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Stable ID shared with CP in the contract. | D09 |
| `country_code` | → `country` | Which service country. Gives a branch its country, and so its booking database. | D27 |
| `name` | text | Display and search. | PP-SEARCH-S01 |
| `time_zone` | text (e.g. `America/Vancouver`) | Tells us what "today" is at the property. Needed for "cancel until the day before check-in" and "review from the first day of the stay". | D06, D29, SRS §2.7 |

- **Event matching (EVENT-01):** CP sends the event's city name and country, not a city ID. PP finds its `city` row by `country_code` and by name compared case- and accent-insensitively (PostgreSQL `unaccent` + `lower`), so "Montréal" = "Montreal".
- **Buys:** no "NYC" vs "New York" mismatches; one place to learn a branch's country and time zone.
- **Costs:** we seed about 20 cities per country and must share the list with CP.
- **Rejected: free text on the branch.** Breaks search and event matching.

### 4.3 `provider_account`

**Why it exists:** PP-REG-S01 (one account per provider, used by the receptionist). It is the login identity and nothing else (E01).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | The "application user ID" carried in the token. | PP-LOGIN-S02 |
| `email` | text, unique, stored lower-case | Login identifier; duplicates rejected. | PP-REG-S01/S02, PP-LOGIN-S01 |
| `phone` | text, unique, E.164 | Second login identifier. Validated with Google's libphonenumber and stored in E.164 (`+`, dialing code, fewer than 13 digits); phone login normalises the same way. | PP-REG-M03, PP-LOGIN-S01 |
| `country_of_residence` | char(2), ISO 3166 code | Required at registration, editable in profile. Checked against the ISO country list built into Java (`Locale.getISOCountries()`), not Property's `country` table, which lists only the countries we serve; so Auth, the lowest module, depends on nothing above it. | PP-REG-S04, PP-PROFILE-S01 |
| `company_name` | text | Required at registration. Also the provider's public name in search. Stays here (Auth); other modules get it through Profile (§3). On change Auth announces "company name changed" and Property rebuilds that provider's `search_text` (§4.8). | PP-REG-S01, PP-SEARCH-S01 |
| `address` | text | Required at registration (the company's address, not a branch's). | PP-REG-S01 |
| `password_hash` | text, **optional** | Local login. Empty for Google accounts, which makes password login impossible for them by construction. | PP-REG-M01, PP-REG-U02 (S07) |
| `auth_provider` | enum `LOCAL`, `GOOGLE` | Which way this account signs in. | PP-REG-U01 (S07) |
| `google_subject` | text, unique, optional | Google's permanent ID for the user. Email can change at Google; this cannot. | PP-LOGIN-U01 (S07) |
| `status` | enum `PENDING_ACTIVATION`, `ACTIVE` | Password login only after activation. | PP-REG-S03 |
| `activation_token_hash` | text, unique, optional | Hash of the link in the activation email. We store a hash, not the token, so a database leak cannot activate accounts. Empty once activated, and always empty for Google accounts. | PP-REG-S03 |
| `activation_expires_at` | timestamp, optional | The link stops working after 24 hours. | PP-REG-S03 |
| `created_at`, `updated_at` | timestamp | Audit and support. | R1 (minimal audit) |

- **Activation link:** resending overwrites both activation fields, which kills the old link. Activating sets `status = ACTIVE` and clears both, so a link works once. An account only ever has one live link, so two fields are enough (see 4.4).
- **Buys:** login code touches one narrow table; the password hash is never loaded when showing a profile.
- **Costs:** a join to show the profile page.
- **Not stored, on purpose:**
  - **Role.** There is one role (provider). The token carries the constant `PROVIDER` (PP-LOGIN-S02). A column with one possible value explains nothing; add it when a second role exists.
  - **Failed-login times and lockout.** In Redis with a sliding 60-second window (PP-LOGIN-M02, §2.1). They expire by themselves and must be fast.
  - **Half-finished Google accounts.** After Google sign-in we hold Google's answer in a short signed token while the user fills in the missing fields (phone, country, company, address), and create the row only when the form is complete (PP-REG-U02). So every row is always complete and no field needs to be optional "just for SSO".
- **Rejected: one wide table with profile fields** (E01). Mixes secrets with public data.
- **Rejected: a separate `sso_identity` table.** We support exactly one SSO provider (PP-REG-U01), so two columns do the job.
- **Google sign-in rules (S07):**
  - Google accounts are saved with `status = ACTIVE` straight away. Google has already confirmed the email, and PP-REG-U02 says no activation email is needed.
  - They are found by `google_subject`, not email: a person can change their Gmail address, but Google's ID for them never changes.
  - They never get a password (PP-REG-U02). `password_hash` stays empty, password login is refused with "use Continue with Google", and the profile page offers no "set a password" option (PP-PROFILE-S01).
  - **Email already used by a password account:** Google sign-in is refused with "This email is registered with a password. Log in with your password." We do not link the two automatically: that would quietly add a second way into someone's account, and each account keeps exactly one way in (PP-REG-U01). The reverse case, registering with a password using an email a Google account already has, is rejected as a duplicate email (PP-REG-S02).

### 4.4 Activation link: two fields, not a table

**Changed 27 Nov (team review).** The first version had an `activation_token` table. It is now two fields on `provider_account` (4.3).

- **Why:** PP-REG-S03 only asks that a link activates the account once and expires. Nothing asks for a history of links, and an account has at most one live link at a time. A table for it broke R1.
- **Buys:** one fewer table and join; a resend automatically kills the previous link.
- **Costs:** two fields on the login table that only matter before activation.
- **Rejected: a separate table.** Its only extra was a history of old links, which no requirement needs.
- **Rejected: Redis.** A Redis restart would strand every unactivated account.

### 4.5 `refresh_token` (stretch S06)

**Why it exists:** PP-LOGIN-U02 (short-lived access tokens plus longer-lived refresh tokens).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Row identity. | |
| `account_id` | → `provider_account` | Whose session. If a used refresh token shows up again (someone copied it), all of the account's rows are revoked. | PP-LOGIN-M03 |
| `token_hash` | text, unique | Hash only, as with the activation link. | Security |
| `expires_at` | timestamp | Longer life (7 days). | PP-LOGIN-U02 |
| `revoked_at` | timestamp, optional | Set on logout and each time the token is swapped for a new one. | PP-LOGIN-M03 |
| `created_at` | timestamp | Audit. | |

- **Buys:** sessions survive a Redis restart; each refresh token works once, so a stolen one is noticed.
- **Log out** affects this device only: its access token goes on the Redis revocation list (§2.1) and its refresh row is revoked. Other devices stay logged in.
- **No "log out everywhere".** No requirement asks for it (R1). When a stolen refresh token is detected, revoking all the account's refresh rows is enough: the other devices' access tokens stop working within 15 minutes.
- **Costs:** one database read per refresh (every 15 minutes per user, not per request); a nightly clean-up of expired rows.
- **Rejected: Redis only.** Simpler, but flushing Redis would sign everyone out, and the SRS reserves the dedicated Redis for revocation checks.
- **In the browser (closed 4 Dec):** the access token is kept in memory only; the refresh token is an `httpOnly`, `Secure`, `SameSite=Strict` cookie scoped to the refresh path. Page scripts cannot read either from storage, and other sites cannot send the cookie.
- **Access tokens are not stored.** They are encrypted tokens (JWE) checked by key. Only the IDs of revoked ones sit in Redis until they would have expired anyway (PP-LOGIN-M03/M04).

### 4.6 `provider_profile`

**Why it exists:** SRS §2.3 (public profile, four categories); PP-PROFILE-M01 (logo); SRS §2.1 (property details are outside the registration form).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `provider_id` | key; ID only (Auth's `provider_account`) | One profile per account: the key is the account's ID, so a second profile is impossible. No foreign key (§3). | SRS §2.1 |
| `category` | enum `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY` | Search filter and display. | SRS §2.3, PP-ROOM-S06, PP-SEARCH-S01 |
| `description` | text, optional | Public text shown to customers. | PP-SEARCH-S02 |
| `logo_path` | text, optional | Key of the resized logo (256×256) in the file store (R2). | PP-PROFILE-M01, PP-EVENT-S02 |
| `updated_at` | timestamp | Audit. | |

- **When the row is made:** when the receptionist first saves the profile. Until it has a category the provider is not shown in search.
- **Public profile interface:** other modules read the provider's public facts here: category, logo, and the company name and joined date that Profile reads from Auth's account summary (§3).
- **Buys:** public data is physically apart from login secrets (BE-M05).
- **Costs:** one join.
- **Why category is on the provider, not the branch or room:** the SRS says "the provider's category" (PP-ROOM-S06) and "four provider categories" (§2.3).

### 4.7 `branch`

**Why it exists:** PP-ROOM-S01 (a provider has many branches; each is a property at an address in our sub-region).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Referenced by rooms, quotes and bookings. | |
| `provider_id` | UUID, indexed, ID only (Auth's `provider_account`) | Owner. Every request checks this, so one provider cannot touch another's branch. | PP-ROOM-S01, §2.4 evidence |
| `name` | text | Tells branches apart ("Downtown", "Airport"). | PP-ROOM-S01 |
| `address` | text | "A property at a particular address". Shown to the customer. | PP-ROOM-S01 |
| `city_id` | → `city` | Gives city, country, time zone and booking database in one link. | PP-ROOM-S01, D27, D29 |
| `created_at` | timestamp | Audit. | |

- **Buys:** country is never stored twice, so a branch's country and its city can never disagree.
- **Costs:** finding a branch's country is a join through `city`. The Booking module looks the country up once, when a quote is made, and puts it in the quote's ID prefix (`US-`/`CA-`). After that the ID alone says which database to use.
- **Constraint:** a branch's city cannot be changed once it has rooms, because that would change the shard key of their quotes and bookings.

### 4.8 `room_listing`

**Why it exists:** PP-ROOM-S02 ("each listing represents a room with a quantity"); PP-ROOM-S03 (view and update); PP-SEARCH-S03 (name, available quantity, price, images).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Kept forever, including after archiving. | PP-ROOM-S04 |
| `branch_id` | → `branch` | Which property. | PP-ROOM-S02 |
| `name` | text | Shown to customers. | PP-SEARCH-S03 |
| `bed_type` | enum `BUNK_BED`, `SINGLE_TWIN_BED`, `DOUBLE_BED` (contract codes) | "Offered room types" and CP's bed filter. | PP-SEARCH-S02, CP-SEARCH-S01 |
| `quantity` | integer > 0 | How many identical rooms exist. Cannot be lowered below the rooms in use (§4.11). | PP-ROOM-S02, SRS §2.4 |
| `capacity` | integer > 0, required | One combined adult/child guest limit per room. Separate adult and child limits were considered, then the simpler combined field was agreed. No default guest limit is invented. | PP team meeting, 15 Dec 2026, about 17:00–23:15 |
| `price_per_night` | integer, cents | Whole cents: no rounding errors. | PP-SEARCH-S03, E10 |
| `currency` | char(3), always `USD` | The contract's money shape carries a currency. Cheap now, painful to add later. | D01, contract §3.2 |
| `description` | text, optional | Room details page. | PP-ROOM-S03 |
| `search_text` | search index column | Words customers can search, built from display labels ("Single/twin bed", "Free WiFi", "Homestay"), so "Single Bed Free WiFi Homestay" matches: room name, bed type, amenity names, provider (company) name, category. A deliberate copy, owned by Property. City is not in it: city is a required SEARCH-01 filter, and a branch's city is fixed once it has rooms (§4.7). | PP-SEARCH-M01 |
| `provider_category` | enum, optional | Copy of the provider's category (`provider_profile`), for the category filter. Empty until the profile is first saved. | PP-SEARCH-S01 |
| `provider_bookable` | boolean | Copy: true when the provider has a category and verified PayPal keys. Search and Event show a provider's rooms only when this is true. | PP-MONEY-M01 |
| `created_at`, `updated_at` | timestamp | Audit; "newest first" lists. | |

- **Buys:** availability is arithmetic (D11, revised 4 Dec): for each requested night, count rooms taken by pending or confirmed bookings and live holds; `free = quantity − the busiest night`. Subtracting every overlapping booking would turn away customers (2 rooms, one booked nights 1–2, one nights 3–4: nights 1–4 still has 1 room free).
- **Costs:** the receptionist cannot assign "Room 101". Not asked for (E03).
- **`search_text` buys** one fast indexed search over several fields (PP-SEARCH-M01). **Refresh rule:**
  - same transaction when the room or its amenities change;
  - when Auth announces "company name changed" or Profile announces "profile changed" (category), Property rebuilds that provider's rooms. A few seconds' delay.
- **Filter copies** `provider_category` and `provider_bookable` follow the same idea. Property owns them:
  - when a room is created, Property asks Profile for the category and Payment "has verified PayPal keys?" and sets both;
  - on Profile's "profile changed" and Payment's "payment account verified", Property refreshes both on all of that provider's rooms.
  - So Property → Payment is a call (at room creation) plus an event. Search filters on the copies inside Property's query, so a filtered search stays one indexed query with no SQL across modules. Event reads only rooms with `provider_bookable = true`, the same as Search.
- The main database stores each fact once. Its only deliberate copies are these three search columns; the booking's record of sale (R4) is the other copy, and it lives in the booking shards.
- **Not stored, on purpose:**
  - **Available quantity.** It depends on the dates asked for, so it is calculated (D11). A stored number would be wrong for every other date range.
  - **Discount.** Lives in `room_discount`, owned by Discount.
  - **A branch's starting price.** It is the cheapest `price_per_night` among the branch's rooms, whatever dates are asked; search sorts by it. Worked out in the search query, so it can never be out of step.
- **Rejected: one row per physical room.** More screens and logic with no requirement behind them.
- **Rejected: a per-date availability table** (room, date, rooms booked), suggested in team review. It is a second copy of what bookings and holds already say, so every booking, cancellation, hold and quantity edit would have to keep it in step. Rooms are in the main database and bookings in the booking databases, so the counter and the bookings could not be saved in one transaction (R3), which is how double-booking creeps in. Counting bookings and live holds under the per-room lock (D11, §7) is always correct. If date-range search ever gets slow, the fix is a cache, not a stored copy.

### 4.9 `room_image`

**Why it exists:** PP-ROOM-S05 (multiple images per room, returned with details).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Row identity. | |
| `room_id` | → `room_listing` | Which room. | PP-ROOM-S05 |
| `file_path` | text | Key of the resized file in the file store (R2), not in the database. | A09 |
| `sort_order` | integer | The first image is the cover. | PP-SEARCH-S03 |

- **Buys:** any number of images (we cap at 10); the database stays small.
- **Costs:** files and rows can drift apart if a delete half-fails. We delete the row first, then the file; a leftover file is harmless.
- **Rejected: images inside the database.** Bloats backups and slows every room query.
- **S04 note:** both backend instances must reach the same files (R8). R2 is outside both, so either instance can save or serve any image.

### 4.10 `amenity` and `room_amenity`

**Why they exist:** PP-ROOM-S06 (four amenities); PP-SEARCH-S01 (four service filters); PP-ROOM-M01 (add and remove assignments using fixed classifications).

`amenity`:

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `code` | text, key | Shared code: `FREE_WIFI`, `KITCHEN`, `WASHING_MACHINE`, `PETS_ALLOWED`, `PRIVATE_BATHROOM`, `AIR_CONDITIONING`, `DISABLED_FACILITIES`. | D09, PP-ROOM-S06, PP-SEARCH-S01 |
| `label` | text | Our display text. CP shows its own. | D09 |

`room_amenity`:

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `room_id` | → `room_listing` | Together they are the key, | PP-ROOM-M01 |
| `amenity_code` | → `amenity` | so a room cannot have the same amenity twice. | PP-ROOM-M01 |

- **Why seven codes:** the two SRS lists differ (four in PP-ROOM-S06, four others in PP-SEARCH-S01). CP merged them and we accept the merged list.
- **Buys:** the database refuses invalid amenities; "rooms with WiFi or Kitchen" is a simple indexed query; adding an eighth amenity is one row.
- **Costs:** two tables for seven values.
- **Rejected: a list column on the room** (E04). Harder to validate and weaker in the data-model review.

### 4.11 `archived_room_listing`

**Why it exists:** PP-ROOM-S04 is explicit: deletion **moves** the room to a **separate archive table**, keeps identity and references, and removes it from active storage.

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | **Same ID** as the original room. "Retain identity". | PP-ROOM-S04 |
| `branch_id` | → `branch` | Which property it belonged to. A real link: branches are never deleted. | PP-ROOM-S04 |
| `name`, `bed_type`, `quantity`, `capacity`, `price_per_night`, `currency` | as in `room_listing` | The preserved record, including the combined guest capacity agreed on 15 Dec. | PP-ROOM-S04; 15 Dec team meeting |
| `description` | text, optional | As in `room_listing`. | PP-ROOM-S04 |
| `amenities` | list of codes (JSON) | Snapshot of the amenity links. | PP-ROOM-S04 |
| `images` | list of paths (JSON) | Snapshot of the image rows. | PP-ROOM-S04 |
| `created_at` | timestamp | When the room was first made. | |
| `archived_at` | timestamp | When it was deleted. | PP-ROOM-S04 |

- **Buys:** active queries cannot return deleted rooms by accident, because they are not in the table. No "forgot `WHERE deleted = false`" bug is possible.
- **Costs:** the move is one transaction that inserts here and deletes from `room_listing`, `room_image` and `room_amenity` (all Property's). Property then announces "room archived" and Discount removes its `room_discount` row in its own transaction (§3).
- **"Rooms in use" hook (round 4):** Property owns it and Booking implements it. Property's change runs under the room lock:
  1. Booking takes the room's advisory lock in the room's booking database (§7).
  2. It counts the rooms in use from today: the most rooms taken on any one night, counting pending and confirmed bookings and live holds whose check-out is after today (property-local date).
  3. If the change is allowed (delete needs 0; a new `quantity` must not be below that number, SRS §2.4 booking-related edit rules), Booking calls back Property's change (archive, or lower `quantity`), which commits in the main database.
  4. Booking releases the lock.
- **No race:** BOOK-00 and BOOK-01 read the room's quantity and archived state inside the same lock, so no hold or booking can slip in between the count and the change. This is not a distributed transaction: the two databases still commit separately, and the lock only puts the two in order. If Property's change fails, nothing changed.
- A hook, not an announcement, because the change must be blocked before it happens.
- **Why amenities and images are JSON here:** an archived room is read-only history. Nobody filters archived rooms by amenity, so two more archive tables would buy nothing.
- **Why bookings survive the move:** they hold the room's ID and a copy of its name and price (R4), in another database, with no foreign key to break.
- **Rule:** deletion is refused while any of the room is in use from today (E05).
- **Rejected: a "deleted" flag.** Contradicts the SRS wording ("separate archive table… remove it from active storage").

### 4.12 `discount_package`

**Why it exists:** PP-DISCOUNT-S01 (multiple packages; in effect until the programme is cancelled).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Copied into quotes as a reference. | PP-DISCOUNT-S02 |
| `provider_id` | UUID, indexed, ID only (Auth's `provider_account`) | Owner. Discounts belong to the provider, so one package can serve rooms in several branches. | §2.8 |
| `name` | text | The receptionist's label ("Summer Premium"). | PP-DISCOUNT-S01 |
| `percent` | integer 1–100 | Percentage only. Cannot be edited: to change it, cancel the package and create a new one. | D07, PP-DISCOUNT-S02 |
| `status` | enum `ACTIVE`, `CANCELLED` | Cancelled packages stop applying. | PP-DISCOUNT-S01 |
| `cancelled_at` | timestamp, optional | When it stopped. Answers "why did this customer get no discount?" | PP-DISCOUNT-S02 |
| `created_at` | timestamp | Audit. | |

- **Buys:** one rule to explain; no fixed-amount edge cases such as a discount larger than the price.
- **Costs:** no "$20 off" offers. Not asked for.
- **Why cancel instead of delete:** old quotes name the package they used, and a booking reaches it through its `quote_id` (`booking` has no package column). The row must stay so they still make sense.
- **Changing or cancelling a package (PP-DISCOUNT-S02)** never changes existing quotes or bookings: the package ID, percent and amounts were copied into the quote (§5.1).
- **No start or end dates:** the SRS says "until that discount programme is cancelled". Dates would add a second way for a discount to end, with nothing asking for it.

### 4.13 `room_discount`

**Why it exists:** PP-DISCOUNT-S01 ("select which policy applies to each room listing").

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `room_id` | key; ID only (Property's `room_listing`) | Being the key means **at most one** package per room. No foreign key (§3). | PP-DISCOUNT-S01 |
| `package_id` | → `discount_package` | The chosen package. A real foreign key: both tables are Discount's. | PP-DISCOUNT-S01 |
| `assigned_at` | timestamp | Audit. | |

- **Buys:** Discount's data stays in Discount's module (R2); the "one policy per room" rule is enforced by the database. Property never knows discounts exist: the website saves the room, then attaches the package with a second call to Discount.
- **Costs:** a join where a column would do; saving a room and attaching its discount are two steps (if the second fails, the receptionist attaches it again).
- **On cancel:** cancelling a package deletes its rows here in the same transaction, so this table only ever points at active packages.
- **On room archive:** Discount listens for "room archived" and deletes the row.
- **Rejected: foreign key to `room_listing` with `ON DELETE CASCADE`.** Property's delete would then remove Discount's rows (R2).
- **Rejected: a column on `room_listing`.** Makes Property's table carry Discount's data.
- **Rejected: many packages per room.** Then we would need a rule for combining them. The SRS says "which policy applies", singular.

### 4.14 `provider_payment_account`

**Why it exists:** PP-MONEY-M01 is a **direct customer-to-provider** payment, so CP must be told who to pay; the quote returns the payee (D03). PP-MONEY-M02 has the provider pay the customer back "from its payment account", so PP must be able to send a payout from that account.

**How the account gets here (changed 4 Dec; replaces "Connect with PayPal"):**

1. On the profile page the receptionist enters the provider's PayPal sandbox app keys (client ID and secret) once.
2. Payment checks them with PayPal and reads the account's merchant ID.
3. Payment encrypts the keys and saves the row. The profile shows only "PayPal verified" and the date, with a **Replace keys** option.

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `provider_id` | key; ID only (Auth's `provider_account`) | One payment account per provider. No foreign key (§3). | PP-MONEY-M01 |
| `client_id_encrypted`, `client_secret_encrypted` | bytea | The provider's sandbox app keys, encrypted with a key from configuration. Used to send return payouts from the provider's own account and check their status. | PP-MONEY-M02 |
| `merchant_id` | text, unique | PayPal's permanent ID for the account, **verified with PayPal from the keys**. Sent in the quote as the payee, so CP's payment goes straight to it, and checked against the payment at BOOK-01. Unique, so one PayPal account cannot serve two providers. | PP-MONEY-M01, D03 |
| `verified_at` | timestamp | When PayPal last accepted the keys. | |
| `updated_at` | timestamp | Last change. | |

- **Write-only:** the keys are never returned by any API, never logged, and only the Payment module reads this table. Other modules ask Payment: Booking for the payee merchant ID, to send a payout and for its status; Property "has verified PayPal keys?" (a call, at room creation). Payment also announces "payment account verified", which Property listens for (§4.8).
- **Buys:**
  - Payouts really come from the provider's account, as PP-MONEY-M02 says. PP never holds booking money.
  - Nobody types where money goes: the merchant ID comes from PayPal, and refunds go to the payer PayPal reported (§5.2).
  - One setup step covers both directions: where customers pay in, and permission to pay them back.
- **Costs:**
  - PP holds secrets of other businesses. A breach of PP could expose them; encryption and the write-only rule limit that (report 6.5).
  - A provider with no row cannot be booked. Search hides them (`room_listing.provider_bookable`, §4.8), and the profile page shows "Add PayPal keys to receive bookings".
- **Replace keys:** overwrites the row after the new keys are verified. Accept only keys of the same PayPal account (same `merchant_id`): a payout sent from the old account cannot be checked with another account's keys, and sending it again from the new account could pay twice.
- **Why its own table, not a profile column:** it is Payment's data (R2), and it keeps secrets out of the public profile (BE-M05).
- **Rejected: "Connect with PayPal"** (27 Nov design). It gave us the merchant ID but no permission to pay from the provider's account, so payouts came from one shared PP account, against PP-MONEY-M02.
- **Rejected: typing the PayPal email.** A typo can pay a stranger, silently.
- **Rejected: PayPal partner onboarding.** The production answer (permission tokens instead of raw keys, same flow), but it needs PayPal to approve us as a partner, which a student project can't count on.
- **Still to check in the sandbox (S5, design report open item 6):** how to read the verified merchant ID from the keys, and that PP can read a payment created by CP's checkout.

### 4.15 `pms_subscription`

**Why it exists:** PP-PMS-S01 ($200 per year through the payment provider; store and show status and active period on the profile page).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Row identity. | |
| `provider_id` | UUID, indexed, ID only (Auth's `provider_account`) | Whose plan. | PP-PMS-S01 |
| `amount` | integer, cents (20000) | What was charged. Kept so a later price change doesn't rewrite history. | PP-PMS-S01 |
| `currency` | char(3) | With amount. | E10 |
| `paypal_order_id` | text, unique | Proof of payment. Unique, so one payment cannot activate two years. | PP-PMS-S01 |
| `status` | enum `PENDING`, `ACTIVE`, `FAILED` | Activated only after successful payment. | PP-PMS-S01 evidence |
| `period_start`, `period_end` | date | The "active period" shown on the profile. | PP-PMS-S01 |
| `created_at` | timestamp | Audit. | |

- **One row per purchase,** so renewals keep history.
- **"Expired" is not a status.** It is `period_end < today`. A stored "expired" would need a job to flip it and would be wrong until that job ran.
- **Buys:** entitlement check is one query (`ACTIVE` and today inside the period).
- **Costs:** none beyond the table.
- **Where the money goes (4 Dec):** the $200 fee is PP's own income, so it is paid into PP's own PayPal sandbox app with PP's keys (a configuration secret), not the provider's. "PP never holds money" means booking money only.
- **PP-PMS-S02** (sharing with another squad) is an Ultimo feature (§2.9.3). §2.9.2 (Medium) defines no extra feature, so at Medium this table only records the entitlement and shows it on the profile. If a cross-platform feature is ever built, it is gated by one "subscription active?" check in Payment.

### 4.16 `shedlock` (stretch S04)

**Why it exists:** with two backend instances (PP-BOOK-U01), each would run the timed payout jobs (payout sender and status check). This table lets only one run each job at a time. The notice sender does not use it (21 Dec, #144): both instances run it, and the instance that takes a notice holds its row for 5 minutes, so both never send it at the same time.

| Field | Type | Why it's there |
|---|---|---|
| `name` | text, key | The job's name. |
| `lock_until` | timestamp | The lock frees itself if a copy crashes mid-job. |
| `locked_at`, `locked_by` | timestamp, text | Which copy ran it, for debugging. |

- **Buys:** no double payout sends or checks.
- **Costs:** one tiny table whose shape is fixed by the ShedLock library.
- **Rejected: a Redis lock.** Works, but then job safety depends on the cache staying up.
- **This is plumbing, not a business entity.** It appears in the ER diagram in its own corner.

---

## 5. Booking Database Entities (one copy per country)

Both booking databases have the same four tables. IDs start with the country code.

### 5.1 `price_quote`

**Why it exists:** D03 (PP calculates the price), D04 (the quote holds the rooms for 15 minutes), PP-DISCOUNT-S02 (document eligibility timing and the effect of policy changes).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | `US-`/`CA-` + UUID, key | The quote number CP sends back with the booking. The prefix routes to this database. | D03, E09 |
| `customer_id` | text | CP's customer ID. No link: CP owns customers (R5). | PP-BOOK-S01 |
| `membership_tier` | enum `STANDARD`, `PREMIUM` | What CP sent with BOOK-00. Decides discount eligibility, at quote time. | D25, PP-DISCOUNT-S02 |
| `provider_id`, `branch_id`, `room_id` | UUID (no link) | What is being held. Plain IDs because the room is in another database. | D11 |
| `check_in`, `check_out` | date | Property-local dates. | D29 |
| `room_quantity`, `adults`, `children` | integer | Checked here: `rooms ≤ adults + children`, otherwise `422 QUANTITY_EXCEEDS_GUESTS`. | PP-BOOK-S02 |
| `nightly_price` | integer, cents | Price copied at quote time. | R4 |
| `discount_package_id`, `discount_percent` | UUID and integer, optional | Which package and what percent, copied at quote time. "Locked at quote". | D07, PP-DISCOUNT-S02 |
| `subtotal`, `discount_amount`, `total` | integer, cents | The numbers CP shows and charges. Stored, not recalculated, so the booking check is "paid = total". | D03 |
| `currency` | char(3) | With the amounts. | E10 |
| `expires_at` | timestamp | Creation time + 15 minutes. After this the hold stops counting. | D04 |
| `consumed_at` | timestamp, optional | Set when a booking uses the quote. A quote works once. | D03, D19 |
| `created_at` | timestamp | Audit. | |

- **Buys:**
  - The price formula exists once, in the system that owns rooms and discounts.
  - A discount cancelled during checkout cannot change what the customer pays.
  - Holds and bookings are in the same database, so "is it free?" is one query under one lock (R3).
  - We can always show what a customer was quoted and why.
- **Costs:** one extra request before payment; expired quotes are kept for audit (small rows, no clean-up job).
- **Discounts (PP-DISCOUNT-S02):**
  - **Eligibility** is decided at quote time, from the membership CP sends with BOOK-00 and the package on the room at that moment.
  - **Calculation:** `discount_amount` = (`subtotal` × percent / 100) rounded half-up to the cent, once, on the whole stay (not per night); `total` = `subtotal` − `discount_amount`.
  - **Policy changes:** the package ID, percent and amounts are copied into the quote, so changing or cancelling a package never changes existing quotes or bookings. A booking reaches its package through `quote_id`.
- **A live hold is:** `consumed_at` empty and `expires_at > clock_timestamp()`, always evaluated inside the room's advisory lock. BOOK-00 (quote) and BOOK-01 (booking) both take that lock and read the room's quantity and archived state inside it, so a hold cannot expire or be counted twice between the check and the save, and the room cannot be archived or reduced meanwhile (§4.11). The database clock is used so the two backend instances cannot disagree.
- **One live hold per customer per room:** a new quote from the same customer for the same room ends their earlier unused one (sets its `expires_at` to now), under the same per-room lock. Otherwise refreshing the checkout page would hold the room several times over.
- **BOOK-01 order (4 Dec, round 5):**
  1. A booking **or a return payout** with this CP request ID exists → return its stored answer (the booking, or the payout with its stored reply code); same ID, different content → `409 DUPLICATE_REQUEST_CONFLICT`.
  2. Payment reads the payment from PayPal with the quote's provider keys. Not captured, or not paid to this provider → `422 PAYMENT_NOT_VERIFIED`. Its `custom_id` names a different quote than the request → `422 PAYMENT_NOT_VERIFIED`; nothing saved, no money moved (that payment belongs to its own quote, which CP books with its own call). So BOOK-01 is always routed by the payment's own quote.
  3. Take the room's advisory lock (after the PayPal call, so no lock is held across the network). All requests for one payment need the same lock, because payment → quote → room.
  4. Inside the lock, in order:
     - (a) this payment already has a booking or a return payout → for the same request ID, the stored reply (two copies of one request racing past step 1); for another request ID, `409 PAYMENT_ALREADY_USED`. Either way no second outcome is made;
     - (b) the quote was already used by another payment → return payout for this payment, `409 ROOM_NOT_AVAILABLE`;
     - (c) captured amount or currency differ from the quote → return payout, `422 PAYMENT_AMOUNT_MISMATCH`;
     - (d) hold live (`consumed_at` empty, `expires_at > clock_timestamp()`) → pending booking (a live hold counts as in use, so its room cannot have been archived or reduced, §4.11);
     - (e) hold expired → re-read the room's quantity and archived state and recount; free → booking; no room, or room archived → return payout, `409 ROOM_NOT_AVAILABLE`.
  - `422 QUOTE_MISMATCH` is only for booking details re-sent in the request that do not match the saved quote, not for the payment amount.
- **Rule:** every payment PP hears about ends in exactly one outcome, one booking or one return payout. CP resends BOOK-01 with the same request ID after a timeout, until it gets an answer (contract v0.5); a payment CP never reports is outside PP's view.
- **The payee is not stored on the quote.** It is read from `provider_payment_account.merchant_id` when the quote is answered.
- **Rejected: holds in Redis.** They would clean themselves up, but cannot be locked together with bookings and leave no record.
- **Rejected: quotes in the main database.** Availability would need two databases at once.

### 5.2 `booking`

**Why it exists:** SRS §2.6: the reservation is our Primary Resource. PP-BOOK-S01 (store the authoritative reservation), PP-BOOK-S02, PP-MONEY-M01–M03, PP-ROOM-M02.

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | `US-`/`CA-` + UUID, key | Never collides across databases; routes by prefix. | E09, BE-M07 |
| `quote_id` | → `price_quote`, unique | The quote this booking used. Unique: one quote, one booking. | D03 |
| `request_id` | text, unique | CP's ID for this request. A repeat returns the original booking. | D19 |
| `request_hash` | text | Fingerprint of the request. Same `request_id` with different content is rejected. | D19 |
| `cancel_request_id` | text, optional, unique where set | CP's request ID of the BOOK-03 that cancelled this booking. Set when CP cancels; empty for receptionist cancels. A repeat returns the recorded result. Unique where set (partial unique index). | BOOK-03 (contract §5.6 rule 7), D19 |
| `cancel_request_hash` | text, optional | Fingerprint of that BOOK-03 request. Same `cancel_request_id` with different content → `409 DUPLICATE_REQUEST_CONFLICT`. Set and empty together with `cancel_request_id`. | BOOK-03 (contract §5.6 rule 7), D19 |
| `customer_id` | text | CP's customer. | PP-BOOK-S01 |
| `customer_email`, `customer_phone`, `customer_country` | text | So the receptionist can contact the guest. Supplied by CP with the booking. | PP-BOOK-S01 ("accept customer details") |
| `provider_id`, `branch_id`, `room_id` | UUID (no link) | Who and what. Used for the receptionist's lists and availability. | PP-ROOM-M02, D11 |
| `provider_name`, `branch_name`, `branch_address`, `room_name` | text | **Copied at booking time** (provider name from Profile's public profile, the rest from Property). The booking stays readable after the room is archived or renamed. | PP-ROOM-S04, R4, D18 |
| `check_in`, `check_out` | date | The booking period. Also what CP uses for review eligibility. | PP-BOOK-S01, D15 |
| `room_quantity`, `adults`, `children` | integer | The order. | PP-BOOK-S02 |
| `total_paid`, `discount_amount`, `currency` | integer cents, char(3) | What was paid. Copied from the quote. | D18 |
| `payment_reference` | text, unique | PayPal's capture ID. Unique, so one payment cannot pay for two bookings. | PP-MONEY-M01, D19 |
| `payer_order_id` | text | CP's order reference. | PP-BOOK-S01 ("order information") |
| `payer_paypal_account_id` | text | The PayPal account that paid, **read from PayPal** when the capture is verified at BOOK-01. Where a return payout goes. Nobody types it. | PP-MONEY-M02 |
| `status` | enum `PENDING`, `CONFIRMED`, `CANCELLED` | Reservation state only. Allowed changes below. | E07, PP-MONEY-M03 |
| `version` | integer, not null, default 1 | Raised once per transaction that changes the booking's status or its payout's status (version rule below). BOOK-04 carries it in the booking snapshot, with the payout inside; CP keeps the highest it has seen. | BOOK-04, D20 |
| `cancelled_by` | enum `CUSTOMER`, `RECEPTIONIST`, optional | Who cancelled. | D06 |
| `cancel_reason` | text, optional | Free text from whoever cancelled. | D06 |
| `decided_at` | timestamp, optional | When it was approved or cancelled. | PP-MONEY-S01 |
| `workflow_archived_at` | timestamp, optional | Receptionist hid it from the active lists. Only for cancelled or past bookings. Not a cancellation: archiving changes nothing else. | PP-ROOM-M02, E11 |
| `created_at`, `updated_at` | timestamp | "Newest pending first"; `updated_at` is for display only. | PP-ROOM-M02 |

**Allowed status changes:**

| From | To | When |
|---|---|---|
| `PENDING` | `CONFIRMED` | Receptionist approves |
| `PENDING` | `CANCELLED` | Customer cancels, or receptionist declines (at any time, even after the check-in date, so an unapproved booking never keeps the money) |
| `CONFIRMED` | `CANCELLED` | Customer or receptionist cancels |

Every change is one guarded statement: `UPDATE booking SET status = ?, version = version + 1, … WHERE id = ? AND status IN (<allowed from-states>)`. Zero rows updated means someone else changed it first: the request gets a conflict and nothing else is saved. No other transition exists, so a cancelled booking can never be confirmed.

**The version rule (round 5, the same everywhere):** `booking.version` rises **once per transaction** that changes the booking's status or its payout's status.

- Cancel + first payout created in one transaction: one raise.
- Payout succeeded or failed: one raise.
- **Retry payout** creating the next attempt: one raise.
- Saving PayPal's batch ID and `sent_at` ("sent") does **not** raise it: the payout's status is still `PENDING`.
- Walk-through: booked (pending) v1, confirmed v2, cancelled + payout pending v3, payout succeeded v4.

**BOOK-03 order (round 5, contract §5.6 rule 7):**

1. A booking with this `cancel_request_id` exists: same `cancel_request_hash` → the recorded result (the booking as BOOK-02 shows it); different hash → `409 DUPLICATE_REQUEST_CONFLICT`. Nothing is changed, so a repeat never starts a second payout.
2. Only then the cancel rule (this customer's booking, `PENDING` or `CONFIRMED`, before the check-in date at the property; otherwise `422 BOOKING_NOT_CANCELLABLE`) and the guarded `UPDATE`, which also saves `cancel_request_id` and `cancel_request_hash`. The first payout and the notice are saved in the same transaction (§5.3).

- **Why `version`, not `updated_at`, orders notices (4 Dec):** two changes inside the same clock tick, or on two backend instances, can carry equal or out-of-order timestamps. A counter bumped inside the guarded `UPDATE` is strictly increasing per booking. A late "confirmed" (version 2) arriving after "cancelled" (version 3) is discarded by CP.
- **Buys:**
  - A booking is a complete receipt on its own. It needs nothing from the main database to be displayed.
  - Three unique fields (`quote_id`, `request_id`, `payment_reference`) make double-booking by retry impossible at the database level (D19).
  - "Cancelled, money-back failed" is easy to show because money-back is its own record (E07).
  - Two receptionists (or a receptionist and the customer) acting at once cannot both win: the guarded `UPDATE` lets exactly one through.
- **Costs:**
  - Copied names go stale if the provider renames. That is intended: the booking shows what was booked.
  - No database link to the room. The Booking module must check the room exists (through Property) when the quote is made.
- **Not stored, on purpose:**
  - **Payment status.** A booking is only created after payment succeeded (PP-MONEY-M01), so it is always "paid". A field that can only hold one value explains nothing (E07).
  - **Review eligibility.** It is derived: status `CONFIRMED` and today (at the property) is on or after `check_in`. CP works it out from the booking list (D15).
  - **Automatic expiry.** Pending bookings never expire (PP-BOOK-S02). Only the 15-minute quote hold does.
  - **A typed payout email.** Removed 4 Dec: refunds go to the account that paid.
- **Pending and confirmed bookings both reserve rooms** (PP-BOOK-S02). Cancelled ones do not.
- **"Rejected" is not a separate status.** A receptionist turning down a pending booking is `CANCELLED` with `cancelled_by = RECEPTIONIST`, and the customer is paid back the same way (D06).
- **Rejected: one combined status** such as `CANCELLED_REFUND_FAILED`. The combinations multiply.

### 5.3 `return_payout`

**Why it exists:** PP-MONEY-M02 (a **separate** provider-to-customer payout from the provider's payment account, not a refund of the original payment); PP-MONEY-M03 (pending, failed or succeeded; failure cause; keep both references); D04 (pay back a customer whose booking could not be made).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | `US-`/`CA-` + UUID, key | Our payout ID. Sent to PayPal as `sender_batch_id` and as the `PayPal-Request-Id` header, so a resend returns the original batch instead of paying twice. The prefix routes to this database. | E09, D05 |
| `quote_id` | → `price_quote` | **Required.** Every payout traces back to a quote, whether a booking was made or not. | D04 |
| `booking_id` | → `booking`, optional | The cancelled booking. Empty when BOOK-01 was refused after payment (room gone, or wrong amount). | PP-MONEY-M02, D04 |
| `payment_reference` | text | The customer's original PayPal payment being returned. Copied, because with no booking there is nowhere else to read it from. BOOK-01 looks it up to avoid a second payout (5.1). | PP-MONEY-M03, D04, D19 |
| `attempt_no` | integer | 1, 2, 3… One row per try. Unique with `payment_reference`. | E08 |
| `amount`, `currency` | integer cents, char(3) | Full amount (D06). Stored anyway so the record stands alone. | D06 |
| `payer_paypal_account_id` | text | Where the money goes: the account that paid, as PayPal reported it at BOOK-01. Copied for the same reason as `payment_reference`. | PP-MONEY-M02 |
| `paypal_batch_id` | text, optional | PayPal's reference for the payout. Empty until sent. "Its own reference". | PP-MONEY-M02 evidence |
| `sent_at` | timestamp, optional | When PayPal took the payout. Empty = still to send; the job sends only these rows. Set with no `paypal_batch_id` = PayPal rejected a repeated `sender_batch_id`, so the payout is on the team's check list (§5.3). | D05 |
| `status` | enum `PENDING`, `SUCCEEDED`, `FAILED` | The actual outcome. Changes only while still `PENDING`. | PP-MONEY-M03 |
| `failure_cause` | text, optional | PayPal's reason, passed on to CP. | PP-MONEY-M03 |
| `version` | integer, not null | The booking's version rule (§5.2): raised once per transaction that changes this payout's status; saving "sent" does not raise it. It **continues across attempts for the same payment**: attempt n+1 starts at attempt n's last version + 1 (attempt 1 starts at 1). CP needs it only for a payout with no booking, which BOOK-04 sends as `returnPayout` with this version (contract v0.5); CP keeps the highest per `paymentReference`. | BOOK-04, D20 |
| `reply_code` | text, optional | The reply BOOK-01 gave when it created this payout (`409 ROOM_NOT_AVAILABLE` or `422 PAYMENT_AMOUNT_MISMATCH`), returned again on a repeat (§5.1, step 1). Set only on attempt 1 of a payout from a refused BOOK-01; empty for retries and for payouts from a cancellation. | D19 |
| `request_id`, `request_hash` | text, optional; `request_id` unique where set | CP's request ID and fingerprint. Set only on attempt 1 of a payout from a refused BOOK-01; empty for retries and for payouts from a cancellation. A retried BOOK-01 whose first answer was a payout is caught at step 1 (§5.1). Unique where set (partial unique index), so one BOOK-01 request makes at most one payout. | D19 |
| `workflow_archived_at` | timestamp, optional | Receptionist archived this returned payment from the Cancelled list. Used only for a payout with no booking (a payout with a booking is archived with its booking). Archiving changes nothing else. | PP-ROOM-M02 |
| `created_at`, `updated_at` | timestamp | When saved; when the job last tried it or saved its result. | |

**Unique (`payment_reference`, `attempt_no`)** (changed 4 Dec from `quote_id`, `attempt_no`): the first payout for a payment can exist only once, whichever path created it (cancellation or "room gone"). Attempt 2 after a failure is still allowed.

**How a payout is sent (4 Dec):**

1. **Saved, not sent.** Cancelling saves the booking change, a `PENDING` payout row and a notice in one transaction. A refused BOOK-01 (room gone, or wrong amount) saves the payout, with the request ID and hash, and its notice the same way.
2. **Sent by a scheduled job** (ShedLock, one instance at a time). It picks `PENDING` rows with `sent_at` empty and asks Payment to send them through PayPal Payouts with the provider's keys, from the provider's account to `payer_paypal_account_id`. `sender_batch_id` and `PayPal-Request-Id` are both our payout `id`, so if the job crashes after PayPal accepted the batch but before we saved them, nobody is paid twice: PayPal refuses the repeat (`400`, field `SENDER_BATCH_ID`) with a link to the original batch, and the job takes the batch ID from that link. On success the job saves `paypal_batch_id` and `sent_at` together; the status stays `PENDING`, so no `version` is raised. If that link is ever missing, the job sets `sent_at` with no batch ID: that takes the payout off the sending list and puts it on the team's check list (`sent_at` set, `paypal_batch_id` empty). Checked in the sandbox on 31 Dec: PayPal looks for a used ID before it checks the balance or the receiver, so any other refusal means the payout was never paid. PayPal remembers an ID for 30 days, so a payout still unsent after 25 days is not sent any more and joins the same check list.
3. **Result by status check.** For payouts with a `paypal_batch_id`, the same job asks Payment for the batch status until PayPal reports success or failure. The status update runs `WHERE status = 'PENDING'`, bumps the payout's `version` (and the booking's, if there is one), and saves a "payout updated" notice, all in one transaction.

**Versions and notices (round 5):**

- One version rule (§5.2): a transaction that changes a payout's status (created with a cancellation, succeeded, failed, next attempt created by **Retry payout**) raises the version once; saving "sent" raises nothing.
- **Payout with a booking:** it travels inside the booking snapshot in BOOK-04, and the change raises `booking.version` once. CP orders by the booking `version` only.
- **Payout with no booking** (BOOK-01 refused after payment): `return_payout.version` follows the same rule and continues across attempts for the same payment (attempt n+1 starts at attempt n's last version + 1). BOOK-04 sends `booking: null` and the contract's `returnPayout` object with `quoteId`, `returnPayoutReference` and that `version` (contract v0.5). CP keeps the highest per `paymentReference`, which `returnPayout` carries.

- **Buys:**
  - every attempt and its failure reason is kept, so a retry never erases the evidence;
  - one table covers both reasons to pay back: a cancellation and a booking that failed after payment;
  - a crash at any point leaves a row the job will finish; calling PayPal inside or right after the transaction was rejected because a crash between the two loses the payout.
- **Costs:** one more table; "the current payout" means "the latest attempt"; two copied fields; the customer waits up to one job interval for the payout to start.
- **Attempt 2:** after a failure the receptionist presses **Retry payout**, which saves the next attempt as `PENDING` and raises the version once. No automatic retry of a failed payout, so a job never sends money twice on its own.
- **Payout with no booking** is shown in the receptionist's Cancelled list as "payment returned, no booking", with the same **Retry payout** when it failed. The receptionist can archive it from that list (`workflow_archived_at`, PP-ROOM-M02); archiving changes nothing else. Workflow archive applies to cancelled or past bookings and to returned payments with no booking.
- **Changed 27 Nov (team review):** `booking_id` was required, which left the D04 case with nothing to attach to.
- **Changed 4 Dec:** `payout_email` removed (the payer comes from PayPal); PayPal webhook removed (status checks instead; the webhook would need registering in every provider's app).
- **Rejected: save a cancelled "booking" for the failed case.** It would keep `booking_id` required, but a booking that never happened would show up as a real booking in the receptionist's lists and in CP's booking list.
- **Rejected: columns on the booking** (E08). A retry would overwrite the first failure.

### 5.4 `outgoing_message`

**Why it exists:** D20 (save, then retry); PP-MONEY-M03 (report actual outcomes to CP); PP-MONEY-S01 (notify CP when a room is booked or cancelled).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | The notice's stable `event_id`. A resend carries the same ID, so CP ignores repeats. | D20 |
| `type` | enum `BOOKING_CONFIRMED`, `BOOKING_CANCELLED`, `PAYOUT_UPDATED` | What happened. | PP-MONEY-M03 |
| `quote_id` | → `price_quote` | **Required.** What it is about, even when no booking exists (payout news for a failed booking). | D04, PP-MONEY-M03 |
| `booking_id` | → `booking`, optional | The booking, when there is one. | |
| `payload` | JSON | Fixed when saved, with the `event_id`. When there is a booking: the full booking snapshot at that moment, with the booking `version` and the payout inside. For a payout with no booking: `booking: null` and the `returnPayout` object (`quoteId`, `paymentReference`, `returnPayoutReference`, status, payout `version`). | D18, BOOK-04 |
| `attempts` | integer | How many tries so far. | D20 |
| `next_attempt_at` | timestamp | When to try again. | D20 |
| `last_error` | text, optional | Why the last try failed. | TW-S04 (blocker evidence) |
| `sent_at` | timestamp, optional | Set when CP answers "got it". | D20 |
| `flagged` | boolean | Set after 10 failures, or at the first 401 or 403 from CP, so the team sees it. Sending continues. | D20 |
| `created_at` | timestamp | Order of events. | |

- **Why it lives in the booking database, not the main one:** the notice is written **in the same transaction** as the status change it reports (R3). Either both are saved or neither is. If the notice were in the main database, a crash between the two saves could confirm a booking and never tell CP.
- **Delivery (4 Dec, updated 21 Dec in #144):** a scheduled job checks for due notices every second, so CP normally hears within a second. If a send fails, it retries with growing gaps (10 s, 30 s, 1 min … then every 10 min) and **never gives up**; after 10 failures, or at the first 401 or 403 (#217), it is flagged for the team. A notice can be late, not lost. Giving up was rejected: CP records the payout status of a refused booking only from our notices, so a dropped notice would leave it wrong for good, and CP learns of a receptionist's decline or cancellation only when the notice arrives. CP's cached booking list is cleared by each notice and also expires after 10 minutes. CP can always re-read a booking with BOOK-02 or BOOK-05. Contract v0.4 says PP stops after 10 tries; v0.5 retries notices with no limit (§10).
- **Order does not matter:** CP keeps the highest booking `version` per booking and, for a payout with no booking, the highest payout `version` per `paymentReference`; it ignores repeats by `event_id`.
- **Buys:** no lost notices, even if CP or our backend restarts mid-demo.
- **Costs:** the retry job looks in both booking databases; CP may see a notice twice and must ignore repeats.
- **Changed from the first draft,** which put this table in the main database.

---

## 6. What We Deliberately Do Not Store

| Thing | Where it really is | Why not here |
|---|---|---|
| Customers, membership | CP | CP owns them (R5). We keep the customer ID and the tier CP told us at quote time. |
| Reviews, ratings, rating statistics | CP; a 10-minute copy in Redis | PP-RATING-S01/M01: PP must not compute these. A stored copy would be a second truth. |
| Events and favourites | CP | PP-EVENT-S01: PP does not take over event administration. |
| Available quantity | Calculated | Depends on the dates asked (D11). |
| Payment status of a booking | Implied | A booking exists only after payment. |
| Failed-login counts, lockouts, revoked tokens | Redis: login | Short-lived and checked on every request (PP-LOGIN-M02/M04). |
| Role | Constant in the token | One role. |
| PayPal status answers | Not kept | Applied once to the payout (only while `PENDING`); asking again changes nothing. |
| A typed payout email | Nowhere | Refunds go to the PayPal account that paid, read from PayPal (§5.2). |
| PP's own PayPal keys (PMS fee) | Configuration secret | PP's income, not provider data (§4.15). |
| Partner tokens (D21) | Signing keys in configuration | Partner tokens are checked by signature, not looked up. |
| Event requests | Not kept | Answered on the same STOMP connection; nothing is needed after the reply. |

---

## 7. Rules the Database Enforces

These are true no matter what the code does. Each one is a sentence for the interview.

| Rule | How |
|---|---|
| No two accounts share an email, phone or Google identity | Unique on each |
| A provider has at most one profile | Profile's key is the provider ID |
| A room cannot have the same amenity twice, or an unknown amenity | Two-part key; link to `amenity` |
| A room has at most one discount package | `room_discount` key is the room |
| A branch can only be in a seeded city | Link to `city` |
| One quote makes at most one booking | Unique `booking.quote_id` |
| One CP request makes at most one booking | Unique `booking.request_id` |
| One BOOK-01 request → at most one payout | `return_payout.request_id` unique where set (partial unique index) |
| One BOOK-03 request cancels at most one booking, once; a repeat returns the recorded result, a changed repeat gets `409 DUPLICATE_REQUEST_CONFLICT` | `booking.cancel_request_id` unique where set (partial unique index) plus `cancel_request_hash`, checked before the cancel rule and the guarded `UPDATE` (§5.2) |
| One payment pays for at most one booking | Unique `booking.payment_reference` |
| Every payout traces back to a quote | `return_payout.quote_id` required |
| One payment has at most one first payout; attempts never repeat | Unique (`payment_reference`, `attempt_no`) on `return_payout` |
| A payout's result is set once | Update only `WHERE status = 'PENDING'` |
| A provider has at most one payment account, and a PayPal merchant serves at most one provider | `provider_payment_account` key is the provider; unique `merchant_id` |
| One PayPal payment activates at most one PMS year | Unique `pms_subscription.paypal_order_id` |
| A notice is saved if and only if the change it reports is saved | Same transaction, same database |
| A booking only moves `PENDING`→`CONFIRMED`, `PENDING`→`CANCELLED` or `CONFIRMED`→`CANCELLED`, and two concurrent changes cannot both win | Guarded `UPDATE … SET status = ?, version = version + 1 WHERE id = ? AND status IN (allowed)`; 0 rows = conflict (§5.2) |
| `booking.version` rises once per transaction that changes the booking's status or its payout's status; saving "sent" does not raise it. `return_payout.version` follows the same rule and continues across attempts for the same payment | `version = version + 1` once, in that transaction (§5.2, §5.3) |
| A room is archived or reduced only if the rooms in use allow it | Property's change runs inside Booking's room lock (§4.11) |
| Two customers cannot both take the last room | BOOK-00 and BOOK-01 take a per-room lock in the booking database, then count bookings and live holds (D11) |

**The per-room lock:** rooms live in the main database, so there is no room row to lock in the booking database. We use PostgreSQL's advisory lock on the room ID for the length of the transaction. It needs no table and frees itself when the transaction ends. Property's archive and quantity changes run under the same lock (§4.11).

**Not enforced by the database, on purpose:** references to another module's table (§3) and from the booking databases to the main one. These are plain indexed IDs; the owning module checks them through the other module's interface when it writes.

---

## 8. Feature Coverage

Every feature group in the PP SRS, and the entities that carry it (M1-P01).

| PP feature group | Tables | Outside PostgreSQL |
|---|---|---|
| 2.1 Registration | `provider_account` | Email service |
| 2.2 Login and sessions | `provider_account`, `refresh_token` | Redis: login; Google (stretch) |
| 2.3 Profile | `provider_profile`, `provider_account` | Cloudflare R2 |
| 2.4 Rooms, images, classification | `country`, `city`, `branch`, `room_listing`, `room_image`, `amenity`, `room_amenity`, `archived_room_listing`; `booking`, `return_payout` for the receptionist's lists | Cloudflare R2 |
| 2.5 Search | `room_listing`, `room_amenity`, `branch`, `city`, `country`, `room_discount`, `discount_package`, `provider_profile`, `provider_account`; `booking`, `price_quote` for free rooms | None |
| 2.6 Reservations and money | `price_quote`, `booking`, `return_payout`, `outgoing_message`, `provider_payment_account` | PayPal; CP |
| 2.7 Rating statistics | None | CP; Redis: cache |
| 2.8 Discounts | `discount_package`, `room_discount`; copied into `price_quote` | None |
| 2.9 PMS subscription | `pms_subscription` | PayPal |
| 2.10 Event suggestions | `room_listing`, `branch`, `city`, `provider_profile`, `provider_account` (read only) | CP; Redis: cache |
| Stretch: backup backend | `shedlock` | Render |

---

## 9. Changes From the First Draft

The draft is the entity list in [entities-architecture.md](entities-architecture.md) and the first ER diagram.

| # | Change | Why |
|---|---|---|
| 1 | `outgoing_message` moved from the main database to the booking databases | It must be saved in the same transaction as the booking change (R3). |
| 2 | `room_listing.discount_package_id` replaced by the `room_discount` table | Module ownership (R2). |
| 3 | `room_listing.max_guests` removed | No requirement (R1). |
| 4 | `provider_account` gains `auth_provider`, `google_subject`; `password_hash` optional; `activated` becomes `status` | Google sign-in (S07). |
| 5 | New `refresh_token` | Refresh tokens (S06). |
| 6 | New `shedlock` | Backup backend (S04). |
| 7 | *(Superseded, see round 3.)* `country` gains `dial_code`, `is_service_country` | Phone validation; residence list vs service countries. |
| 8 | *(Superseded, see 4 Dec review.)* `booking` gains `request_id`, `request_hash`, contact fields, `payout_email`, `payer_order_id`, `decided_at`, `cancel_reason` | D19, D06, CP's accepted proposals. |
| 9 | `price_quote` stores `nightly_price`, `discount_percent`, `subtotal`, `discount_amount` | "Locked at quote" must be visible in the data (D07). |
| 10 | `archived_room_listing` keeps amenities and images as JSON snapshots | No archive tables for child rows. |
| 11 | `return_payout` gains `attempt_no`; its ID carries the country prefix | Retries; routing PayPal's notice. |
| 12 | `return_payout` is owned by Booking, not Payment | Same transaction as cancellation; only Booking knows shards. |
| 13 | *(Superseded, see 4 Dec review.)* New `provider_payment_account`, filled by "Connect with PayPal" | The quote must name who CP pays (PP-MONEY-M01). The draft had nowhere to keep it. Connecting through PayPal avoids typos paying a stranger. |
| 14 | `activation_token` table replaced by two fields on `provider_account` | Team review, 27 Nov: one live link per account, no history needed (R1). |
| 15 | *(Superseded, see 4 Dec review.)* `return_payout` gains required `quote_id`, `payment_reference`, `payout_email`; `booking_id` becomes optional | Team review, 27 Nov: D04's "paid but room gone" case has no booking to attach the payout to. |
| 16 | `outgoing_message` gains required `quote_id`; `booking_id` becomes optional | Same reason: payout news for a failed booking must still reach CP. |
| 17 | Logo and room image files move from a folder volume to Cloudflare R2 (no table change) | 29 Nov: on Render the two backend instances cannot share a disk (A09, A17). |

**4 Dec (architecture review).** These supersede rows 8, 13 and 15 where they differ.

| # | Change | Why |
|---|---|---|
| 18 | `booking`: `payout_email` removed; `payer_paypal_account_id` added | Refunds go to the PayPal account that paid, read from PayPal at BOOK-01. Nobody types where money goes. |
| 19 | `booking.version` added; notices carry it and CP keeps the highest | Replaces "newest `updated_at` wins": a counter in the same `UPDATE` cannot tie or run backwards. `updated_at` is display only. |
| 20 | Allowed booking status changes, each a guarded `UPDATE` | A cancelled booking can never be confirmed; concurrent changes cannot both win. |
| 21 | *(Superseded, see round 3.)* `return_payout`: `payout_email` removed; `payer_paypal_account_id` added; unique (`payment_reference`, `attempt_no`) replaces (`quote_id`, `attempt_no`) | One payment, one first payout, whichever path created it (change 8). |
| 22 | Payouts sent by a scheduled job from the provider's account; `sender_batch_id` and `PayPal-Request-Id` = payout ID; results by status check; webhook removed | PP-MONEY-M02 "from its payment account"; a crash cannot lose or double a payout. |
| 23 | `provider_payment_account`: `paypal_email` removed; encrypted sandbox app keys, verified `merchant_id` (unique), `verified_at` added; "Connect with PayPal" removed | PP needs permission to pay from the provider's account. Keys are write-only, read only by Payment. |
| 24 | PMS fee paid into PP's own PayPal app with PP's keys | It is PP's income, not booking money. |
| 25 | Foreign keys only inside one module; cross-module references become indexed ID columns (§3). `provider_profile.account_id` renamed `provider_id` | Only the owning module writes its tables (R2); a foreign key or cascade across modules breaks that. |
| 26 | `outgoing_message`: payload is the full snapshot with `version` and payout status; `flagged` added; retries never stop | A notice can be late, never lost (change 5). |
| 27 | Live hold checked with `clock_timestamp()` inside the room lock in BOOK-00 and BOOK-01; quotes kept, no clean-up | One clock for both backend instances; quotes are audit records. |
| 28 | Availability uses the busiest night (no table change) | The old count turned away real customers (change 1). |
| 29 | *(Superseded, see round 5.)* `search_text` refresh rules stated; company name stays in Auth, which announces renames | The copy needs an owner and a refresh rule (changes 7, 9). |
| 30 | Redis: cache holds ratings only; no publish/subscribe | Event requests are answered on CP's own STOMP connection; S09 dropped. |

**4 Dec, round 3.** These supersede rows 7 and 21 where they differ.

| # | Change | Why |
|---|---|---|
| 31 | `country`: only US and CA, seeded; `dial_code` and `is_service_country` dropped | Both service countries use +1; the flag would always be true. Residence uses Java's ISO list, phones use libphonenumber (E.164). |
| 32 | *(Superseded, see rounds 4–5.)* `return_payout` gains `version` and `reply_code` | Payouts with no booking need their own ordering; a repeated BOOK-01 must return the same reply. |
| 33 | `room_listing` gains `provider_category` and `provider_bookable` | Filter copies so Search filters inside Property's query; only providers with verified PayPal keys are shown. |
| 34 | *(Superseded, see round 4.)* "Can this room be deleted?" hook renamed "rooms in use"; also guards lowering `quantity` | SRS §2.4 booking-related edit rules. |
| 35 | *(Superseded, see round 4.)* BOOK-01 order rewritten (§5.1); payment read before the room lock | No lock across the network; every payment PP hears about ends in one outcome. |
| 36 | Login failures kept as a Redis sorted set | True sliding 60-second window (PP-LOGIN-M02). |

**4 Dec, round 4.** These supersede rows 32, 34 and 35 where they differ.

| # | Change | Why |
|---|---|---|
| 37 | *(Superseded, see round 5.)* One payout-ordering rule: a payout with a booking travels in the booking snapshot and raises `booking.version`; a payout with no booking is sent as `returnPayout` with its own `version` | Matches contract v0.4; CP needs the payout version only when there is no booking. |
| 38 | *(Superseded, see round 5.)* `return_payout` gains `request_id` (unique where set) and `request_hash`, set only on attempt 1 of a payout from a refused BOOK-01, like `reply_code`; and `sent_at` | A retried BOOK-01 whose first answer was a payout is answered at step 1; `sent_at` marks what is left to send, and with no batch ID it marks a payout for the team to check. |
| 39 | BOOK-01 error codes follow the contract: `422 PAYMENT_AMOUNT_MISMATCH`, `409 PAYMENT_ALREADY_USED`, `422 QUANTITY_EXCEEDS_GUESTS` | `QUOTE_MISMATCH` is only for re-sent details that do not match the quote. |
| 40 | Room delete and quantity change run under Booking's room lock; BOOK-00 and BOOK-01 read quantity and archived state inside it | Closes the race between the count and the change. |
| 41 | `provider_bookable` set at room creation (Profile and Payment asked) and refreshed on their events | A new room is correct from the start. |
| 42 | Discount eligibility, calculation and policy changes stated; package percent cannot be edited | PP-DISCOUNT-S02. |
| 43 | Branch city fixed once it has rooms; starting price = cheapest nightly price; PMS-S02 is Ultimo | Shard key safety; one simple sort; §2.9.2 Medium defines no extra feature. |

**4 Dec, round 5.** These supersede rows 29, 32, 37 and 38 where they differ.

| # | Change | Why |
|---|---|---|
| 44 | `booking` gains `cancel_request_id` (unique where set) and `cancel_request_hash`, set when CP cancels; BOOK-03 checks them before the cancel rule and the guarded `UPDATE` | Contract §5.6 rule 7: a repeated BOOK-03 returns the recorded result and never starts a second payout; a changed repeat gets `409 DUPLICATE_REQUEST_CONFLICT`. |
| 45 | One version rule: `booking.version` rises once per transaction that changes the booking's or its payout's status; saving "sent" does not raise it | One rule, stated the same way everywhere (confirmed v2, cancelled + payout pending v3, payout succeeded v4). |
| 46 | `return_payout.version` follows the same rule and continues across attempts for the same payment; CP keeps the highest per `paymentReference` | A retried booking-less payout must still order after the failed attempt; `returnPayout` carries `quoteId`. |
| 47 | `return_payout` gains `workflow_archived_at` | The receptionist can archive a payment returned with no booking from the Cancelled list (PP-ROOM-M02). |
| 48 | `search_text` no longer includes city; "rebuilt when its city changes" removed | City is a required SEARCH-01 filter, and a branch's city is fixed once it has rooms. |
| 49 | Event reads only rooms with `provider_bookable = true`; Payment's "has verified PayPal keys?" call listed with its "payment account verified" event | Event must not suggest a provider CP cannot pay, the same as Search. |
| 50 | BOOK-01 step 4(a) covers two copies of one request racing past step 1 (stored reply); feature coverage (§8) and the contract v0.5 list aligned with the design report | One wording in every document. |

---

## 10. Open Items

| Item | What could change | Blocked on |
|---|---|---|
| **D16 Rating statistics** | Rule agreed 28 Nov; CP's written confirmation in the contract still to come. Nothing in PostgreSQL. | CP |
| **Sandbox checks** | How to read the verified merchant ID from a provider's keys; that PP can read a payment created by CP's checkout. Done 31 Dec: a reused `sender_batch_id` is refused with a link to the original batch (§5.3). May change how `merchant_id` is filled, not the table. | S5, Milestone 2 |
| **Contract v0.5** | EVENT-01 sent on the STOMP connection and EVENT-02 replied to CP's own queue; CP creates the event `requestId` and reuses it on resend; PP closes the connection hourly; `payoutEmail` removed from BOOK-01 and the shared booking format; quote ID in the PayPal order's `custom_id` (another quote → `422 PAYMENT_NOT_VERIFIED`); CP resends BOOK-01 with the same request ID after a timeout; `version` in BOOK-04 replaces `updatedAt` (and in `returnPayout` for a payout with no booking); notices retried with no limit (gaps capped at 10 minutes); ratings removed from SEARCH-01 (`ProviderSummary` split so EVENT-02 keeps them); room name added to the full-text fields; DISCOUNT-01's leftover overview row removed | CP, asked 4 Dec |
| **Login Redis restarts** | Handled: it saves to disk, so the revocation list and lockouts survive a restart (§2.1). If the file were lost, a logged-out access token could work until it expires (at most 15 min); refresh tokens are in PostgreSQL and stay revoked. | Team (S1) to confirm |
| **Hold length, image limits** | Settings, not schema: 15 min, 10 images / 5 MB. | None |

**Closed since 27 Nov:** D14 (no ratings or comments in search; lecturer, 30 Nov; contract v0.5 drops `overallRating` and `reviewCount` from SEARCH-01 only; EVENT-02 keeps them, as PP-EVENT-S02 requires); D08 (one search result per branch, agreed with CP 28 Nov); lockout length (15 min); live messages with two backend instances (event request and reply on one STOMP connection, S09 dropped); second payout attempt (receptionist presses **Retry payout**); notices after 10 failures (flagged, still retried); Redis: cache or CP down (search is unaffected, it uses no ratings; Event ranks providers with no cached rating last); tokens in the browser (access token in memory, refresh token in an `httpOnly`, `Secure`, `SameSite=Strict` cookie; §4.5); when the profile row is made (first save; §4.6); PMS sharing (PP-PMS-S02 is Ultimo, §2.9.3; nothing extra at Medium, 4 Dec); the race between deleting a room and a booking (closed by the room lock, §4.11).
