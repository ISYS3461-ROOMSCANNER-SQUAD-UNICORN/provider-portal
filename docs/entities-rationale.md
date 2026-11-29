# Provider Portal: Entities Rationale

**Team:** Provider Portal (PP)
**Backend:** modular monolith (Spring Boot 3 + Spring Modulith, PostgreSQL, Redis)
**Prepared:** 26 Nov 2026
**Status:** Source of truth for the data model. The ER diagram, the design report and the M1 presentation must agree with this file. If they differ, this file wins until it is changed here first.

**Built from:**

- `ProviderPortalSRS_v1.0.pdf`, `CommonRequirements_v1.0.pdf`, `CustomerPortalSRS_v1.0.pdf`
- [decisions.md](decisions.md) (D01–D31; D08 and D16 still pending)
- [entities-architecture.md](entities-architecture.md) (E01–E11, A01–A19)
- [stretch-goals.md](stretch-goals.md): **we take every stretch goal except S05 (headless UI)**
- [api-contract-conflicts.md](api-contract-conflicts.md)

**Stretch goals that touch the data model:**

| Stretch goal | Effect on data |
|---|---|
| S04 Backup booking backend | Backend must hold no state. Adds `shedlock`. |
| S06 Refresh tokens | Adds `refresh_token`. |
| S07 Google sign-in | Adds `auth_provider`, `google_subject`; `password_hash` becomes optional. |
| S09 Live receptionist updates | No new table. Uses the live connection we already run. |
| S02, S03, S08 | No effect on data (S08 is already D05). |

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
| R4 | **A booking is a record of what was sold.** It copies the facts at the time of sale and never changes when the room, price or discount later changes. | PP-ROOM-S04 (keep references after room deletion), PP-DISCOUNT-S02 (effect of policy changes on existing bookings). |
| R5 | **We store what CP owns as an ID only.** | INT intro: respect each subsystem's authoritative data. PP-RATING-S01: do not recalculate CP's results. |
| R6 | **Short-lived things go in Redis; things we must be able to explain later go in PostgreSQL.** | PP-LOGIN-M04, BE-M08. A hold that vanished cannot be explained to a customer. |
| R7 | **Fixed lists are tables or enums, never free text.** | PP-ROOM-M01 (fixed classifications), D09 (shared codes). |
| R8 | **The backend keeps nothing in memory between requests.** | S04: two backend copies must be interchangeable. |

---

## 2. Where Data Lives

| Store | Holds | Why separate |
|---|---|---|
| **Main database** (PostgreSQL) | Accounts, profiles, places, branches, rooms, amenities, discounts, payment account, PMS subscription, job locks | Read-heavy, small, needed by search. One copy. |
| **Booking database: USA** (PostgreSQL) | Quotes, bookings, return payouts and outgoing notices for branches in the USA | BE-M07: shard the Primary Resource. D27: split by branch country. |
| **Booking database: Canada** (PostgreSQL) | Same tables, for branches in Canada | Same. |
| **Redis: login** (dedicated) | Token blacklist, failed-login counters, lockouts, Google sign-in state (§2.1) | PP-LOGIN-M04 says "dedicated Redis instance". |
| **Redis: cache** | Rating summaries and statistics from CP, kept 10 minutes (§2.1) | BE-M08, D13, D28. Flushing it must never log anyone out. |
| **File store: Cloudflare R2** (outside service) | Logo and room image files | A09 (updated 29 Nov). The database stores only the file's key. Both backend instances share it, and the website and CP load images from it by public link. MinIO stands in for it in development. |

**Why the shard key is the branch's country (D27):**

- A booking always belongs to exactly one branch, and a branch never changes country. So the key never changes and no booking ever has to move.
- Every booking request already carries the room, so we know the country before touching a booking database.
- The ID prefix (`US-…`, `CA-…`) tells us the database with no lookup (E09).
- **Cost:** a list that spans countries (a customer's bookings; a provider with branches in both countries) asks both databases and merges. Two databases, so this is cheap.
- **Rejected: by provider.** A provider's bookings would sit together, but routing needs a lookup table and the split would be uneven.
- **Rejected: by customer.** PP does not own customers, and the receptionist's lists (our most common read) would hit every database.

### 2.1 Redis Keys

Redis holds what is short-lived, checked often, or safe to lose (R6). It is not on the ER diagram, so this is its schema. Keys are named `area:id`.

**Redis: login** (dedicated, PP-LOGIN-M04). Owned by Auth.

| Key | Value | Expires | Written by / when | Read by / when | Why |
|---|---|---|---|---|---|
| `revoked:{tokenId}` | `1` | When the access token would have expired (at most 15 min) | Auth, on logout | Auth, on **every** logged-in request | The **blacklist**. Access tokens are not stored (§4.5), so a logged-out one can only be stopped by listing it. PP-LOGIN-M03/M04. |
| `login-fail:{accountId}` | Count of failed logins | 60 s from the first failure | Auth, on each wrong password | Auth, on each login attempt | PP-LOGIN-M02: 5 failures in 60 seconds. Keyed by **account**, so email and phone attempts add up together. Failures for an email or phone with no account are not counted. |
| `lockout:{accountId}` | `1` | 15 min (proposal, see §10) | Auth, on the 5th failure | Auth, before checking the password | PP-LOGIN-M02 asks us to document the lockout length and recovery: the account unlocks by itself when the key expires. |
| `oauth-state:{state}` | Where to return after Google sign-in | 10 min | Auth, when sending the user to Google | Auth, when Google sends the user back | Google sign-in (S07) must check that the reply matches a request we started. Kept here, not in the backend's memory, so either backend copy can finish the sign-in (R8, S04). |

**Redis: cache.** Owned by Rating, except the PayPal key, owned by Payment.

| Key | Value | Expires | Written by / when | Read by / when | Why |
|---|---|---|---|---|---|
| `rating:{providerId}` | Overall rating and review count (JSON) | 10 min | Rating, after one batch request to CP (RATING-02) for every provider it didn't have | Search and Event, through Rating | BE-M08, D13, D28. A search page or an event top-two needs ratings for many providers; asking CP once per provider would be slow. Providers with no reviews are cached too (`null`, 0), so we don't keep asking. |
| `rating-stats:{providerId}` | Full statistics for the receptionist's ratings page (JSON) | 10 min | Rating, after RATING-01 | Rating, when the ratings page opens | Same reason. PP-RATING-S01/M01 need no real-time updates, so 10 minutes old is acceptable. |
| `paypal-connect-state:{state}` | Which provider started "Connect PayPal" | 10 min | Payment, when sending the receptionist to PayPal | Payment, when PayPal sends them back | Checks PayPal's reply matches a request we started (§4.14). Kept in Redis so either backend copy can finish it (R8). Losing it only means "please try again". |

**Live messages between backend copies** (S04 with D23 and S09): Redis publish/subscribe on the cache instance, channels `live:event-suggestions` and `live:bookings:{providerId}`. Nothing is stored: a message reaches whichever backend copy holds the browser's or CP's live connection, then disappears. Still a proposal (§10).

**How the two instances are set up differently:**

| | Redis: login | Redis: cache |
|---|---|---|
| **When full** | Never drops keys (refuse new writes instead). Dropping a `revoked:` key would bring a logged-out token back to life. | Drops the least recently used keys. Losing a cached rating only costs one more call to CP. |
| **Saved to disk** | Yes (append-only file), so a restart keeps the blacklist and lockouts. | No. An empty cache after a restart is fine. |
| **If it is down** | Logged-in requests and logins are refused with "temporarily unavailable" (503). We cannot check the blacklist, so we do not guess. Wrong passwords still get the normal "wrong details" error when it is up. | Ratings are fetched from CP directly (slower). If CP is also down, search still answers, with rating `null` (§10). |

- **Buys:** each key has one owner, one job and an expiry, so nothing in Redis needs cleaning up by hand. The blacklist is checked in memory on every request, which is fast.
- **Costs:** Redis: login is a single point of failure for logging in. That is the price of checking every token (PP-LOGIN-M03/M04); a second copy is out of scope at Medium.
- **No invalidation on change:** CP does not tell us when ratings change (no real-time requirement), so cached ratings simply expire after 10 minutes. This is the "expiry or invalidation behaviour" BE-M08 asks us to state.
- **Not cached, on purpose:** search results (D28). They depend on dates, filters and live availability, so a cached page would often be wrong; the spreadsheet's optional search-cache ticket is not needed for BE-M08.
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
| **Search** | Nothing. Reads through Property, Discount, Rating and Booking (for availability). | n/a |
| **Rating** | Nothing in PostgreSQL. Owns the rating cache. | Redis: cache |
| **Event** | Nothing. | n/a |
| *Common* | `shedlock` | Main |

**Three ownership choices worth defending:**

- **`return_payout` belongs to Booking, not Payment.** It must be written in the same transaction as the booking's cancellation (R3), and only Booking's data layer knows about shards (A03). Payment is the PayPal gateway: it sends money and receives PayPal's notices, then tells Booking the result through Booking's interface.
- **Discount stays its own module (team review, 27 Nov).** We considered removing it: the room-to-package link would move to Property and `discount_package` to Booking. It would save one call (`getActiveDiscount(roomId)`), but:
  - a package belongs to the provider, and a provider can have branches in both countries, so there is no single booking database to hold it;
  - Property would point at a Booking table while Booking already reads Property, a loop between modules that the Spring Modulith check rejects (BE-M03/M04);
  - discounts are their own SRS feature group (2.8), and BE-M01 asks for a module per feature group.
- **`room_discount` belongs to Discount, not Property.** "Which package applies to which room" is a discount fact (PP-DISCOUNT-S01). Putting a `discount_package_id` column on the room would make Property's table carry Discount's data.
- **Search owns no tables.** It would otherwise need a second copy of room data to keep in step.

**Database links across modules:** inside the main database we keep foreign keys even between modules (for example `branch.provider_id → provider_account.id`). This buys integrity for free. The cost is that splitting a module into its own database later means dropping those keys. Code still never joins across modules. Between the main database and the booking databases no foreign key is possible, so those references are plain IDs plus copied facts (R4).

---

## 4. Main Database Entities

### 4.1 `country`

**Why it exists:** PP-REG-S04 needs country of residence as a selectable list. PP-ROOM-S01 needs branch country limited to our sub-region. D01 fixes the service countries as USA and Canada.

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `code` | char(2), key | ISO code (`US`, `CA`, `VN`…). Stable, short, shared with CP. Also the booking ID prefix. | D09, E09 |
| `name` | text | Shown in the dropdown. | PP-REG-S04 |
| `dial_code` | text | Used to check phone numbers start with a real dialling code. | PP-REG-M03 |
| `is_service_country` | boolean | True only for US and CA. Branches may only be created where this is true. | PP-ROOM-S01, D01 |

- **Buys:** one list serves two different jobs (residence: every country; branches: only two) without two tables.
- **Costs:** about 250 seeded rows.
- **Rejected: an enum in code.** Residence needs every country; an enum of 250 values is worse than a table.
- **Note:** country of residence, phone dialling code and branch country are three independent things (PP-REG-S04). Nothing in the model derives one from another.

### 4.2 `city`

**Why it exists:** PP-ROOM-S01 (branch city in the sub-region); PP-SEARCH-S01 (search by city); PP-EVENT-S02 (top two in the event's city). City names must match CP's exactly or search and events silently return nothing (E02).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Stable ID shared with CP in the contract. | D09 |
| `country_code` | → `country` | Which service country. Gives a branch its country, and so its booking database. | D27 |
| `name` | text | Display and search. | PP-SEARCH-S01 |
| `time_zone` | text (e.g. `America/Vancouver`) | Tells us what "today" is at the property. Needed for "cancel until the day before check-in" and "review from the first day of the stay". | D06, D29, SRS §2.7 |

- **Buys:** no "NYC" vs "New York" mismatches; one place to learn a branch's country and time zone.
- **Costs:** we seed about 20 cities per country and must share the list with CP.
- **Rejected: free text on the branch.** Breaks search and event matching.

### 4.3 `provider_account`

**Why it exists:** PP-REG-S01 (one account per provider, used by the receptionist). It is the login identity and nothing else (E01).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | The "application user ID" carried in the token. | PP-LOGIN-S02 |
| `email` | text, unique, stored lower-case | Login identifier; duplicates rejected. | PP-REG-S01/S02, PP-LOGIN-S01 |
| `phone` | text, unique, `+` code and digits | Second login identifier, same form as at registration. | PP-REG-M03, PP-LOGIN-S01 |
| `country_of_residence` | → `country` | Required at registration, editable in profile. | PP-REG-S04, PP-PROFILE-S01 |
| `company_name` | text | Required at registration. Also the provider's public name in search. | PP-REG-S01, PP-SEARCH-S01 |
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
  - **Failed-login count and lockout.** In Redis with a 60-second window (PP-LOGIN-M02). They expire by themselves and must be fast.
  - **Half-finished Google accounts.** After Google sign-in we hold Google's answer in a short signed pass while the user fills in the missing fields (phone, country, company, address), and create the row only when the form is complete (PP-REG-U02). So every row is always complete and no field needs to be optional "just for SSO".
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
- **Log out** affects this device only: its access token goes on the Redis blacklist (§2.1) and its refresh row is revoked. Other devices stay logged in.
- **No "log out everywhere".** No requirement asks for it (R1). When a stolen refresh token is detected, revoking all the account's refresh rows is enough: the other devices' access tokens stop working within 15 minutes.
- **Costs:** one database read per refresh (every 15 minutes per user, not per request); a nightly clean-up of expired rows.
- **Rejected: Redis only.** Simpler, but flushing Redis would sign everyone out, and the SRS reserves the dedicated Redis for revocation checks.
- **Access tokens are not stored.** They are encrypted passes (JWE) checked by key. Only the IDs of revoked ones sit in Redis until they would have expired anyway (PP-LOGIN-M03/M04).

### 4.6 `provider_profile`

**Why it exists:** SRS §2.3 (public profile, four categories); PP-PROFILE-M01 (logo); SRS §2.1 (property details are outside the registration form).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `account_id` | key, → `provider_account` | One profile per account. Sharing the key enforces "exactly one". | SRS §2.1 |
| `category` | enum `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY` | Search filter and display. | SRS §2.3, PP-ROOM-S06, PP-SEARCH-S01 |
| `description` | text, optional | Public text shown to customers. | PP-SEARCH-S02 |
| `logo_path` | text, optional | Key of the resized logo (256×256) in the file store (R2). | PP-PROFILE-M01, PP-EVENT-S02 |
| `updated_at` | timestamp | Audit. | |

- **Buys:** public data is physically apart from login secrets (BE-M05).
- **Costs:** one join.
- **Why category is on the provider, not the branch or room:** the SRS says "the provider's category" (PP-ROOM-S06) and "four provider categories" (§2.3).

### 4.7 `branch`

**Why it exists:** PP-ROOM-S01 (a provider has many branches; each is a property at an address in our sub-region).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Referenced by rooms, quotes and bookings. | |
| `provider_id` | → `provider_account` | Owner. Every request checks this, so one provider cannot touch another's branch. | PP-ROOM-S01, §2.4 evidence |
| `name` | text | Tells branches apart ("Downtown", "Airport"). | PP-ROOM-S01 |
| `address` | text | "A property at a particular address". Shown to the customer. | PP-ROOM-S01 |
| `city_id` | → `city` | Gives city, country, time zone and booking database in one link. | PP-ROOM-S01, D27, D29 |
| `created_at` | timestamp | Audit. | |

- **Buys:** country is never stored twice, so a branch's country and its city can never disagree.
- **Costs:** finding a branch's country is a join through `city`. The Booking module looks the country up once, when a quote is made, and puts it in the quote's ID prefix (`US-`/`CA-`). After that the ID alone says which database to use.
- **Constraint:** a branch's city cannot be changed once it has bookings, because that would change the shard key.

### 4.8 `room_listing`

**Why it exists:** PP-ROOM-S02 ("each listing represents a room with a quantity"); PP-ROOM-S03 (view and update); PP-SEARCH-S03 (name, available quantity, price, images).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Kept forever, including after archiving. | PP-ROOM-S04 |
| `branch_id` | → `branch` | Which property. | PP-ROOM-S02 |
| `name` | text | Shown to customers. | PP-SEARCH-S03 |
| `bed_type` | enum `BUNK`, `SINGLE_TWIN`, `DOUBLE` | "Offered room types" and CP's bed filter. | PP-SEARCH-S02, CP-SEARCH-S01 |
| `quantity` | integer > 0 | How many identical rooms exist. | PP-ROOM-S02 |
| `price_per_night` | integer, cents | Whole cents: no rounding errors. | PP-SEARCH-S03, E10 |
| `currency` | char(3), always `USD` | The contract's money shape carries a currency. Cheap now, painful to add later. | D01, contract §3.2 |
| `description` | text, optional | Room details page. | PP-ROOM-S03 |
| `search_text` | search index column | Words customers can search: room name, bed type, amenity names, provider name, category, city. Rebuilt when any of those change. | PP-SEARCH-M01 |
| `created_at`, `updated_at` | timestamp | Audit; "newest first" lists. | |

- **Buys:** availability is arithmetic (D11): `quantity − rooms in overlapping bookings − rooms in live holds`.
- **Costs:** the receptionist cannot assign "Room 101". Not asked for (E03).
- **`search_text` buys** one fast indexed search over several fields (PP-SEARCH-M01). **It costs** a refresh when the provider renames itself or edits amenities. We accept a few seconds' delay there.
- **Not stored, on purpose:**
  - **Available quantity.** It depends on the dates asked for, so it is calculated (D11). A stored number would be wrong for every other date range.
  - **Discount.** Lives in `room_discount`, owned by Discount.
  - **Maximum guests.** The SRS rule is only `rooms ≤ adults + children` (PP-BOOK-S02). No requirement, no field (R1).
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
| `name`, `bed_type`, `quantity`, `price_per_night`, `currency` | as in `room_listing` | The preserved record. | PP-ROOM-S04 |
| `description` | text, optional | As in `room_listing`. | PP-ROOM-S04 |
| `amenities` | list of codes (JSON) | Snapshot of the amenity links. | PP-ROOM-S04 |
| `images` | list of paths (JSON) | Snapshot of the image rows. | PP-ROOM-S04 |
| `created_at` | timestamp | When the room was first made. | |
| `archived_at` | timestamp | When it was deleted. | PP-ROOM-S04 |

- **Buys:** active queries cannot return deleted rooms by accident, because they are not in the table. No "forgot `WHERE deleted = false`" bug is possible.
- **Costs:** the move is one transaction that inserts here and deletes from four tables.
- **Why amenities and images are JSON here:** an archived room is read-only history. Nobody filters archived rooms by amenity, so two more archive tables would buy nothing.
- **Why bookings survive the move:** they hold the room's ID and a copy of its name and price (R4), in another database, with no foreign key to break.
- **Rule:** deletion is refused while the room has upcoming pending or confirmed bookings (E05).
- **Rejected: a "deleted" flag.** Contradicts the SRS wording ("separate archive table… remove it from active storage").

### 4.12 `discount_package`

**Why it exists:** PP-DISCOUNT-S01 (multiple packages; in effect until the programme is cancelled).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Copied into quotes as a reference. | PP-DISCOUNT-S02 |
| `provider_id` | → `provider_account` | Owner. Discounts belong to the provider, so one package can serve rooms in several branches. | §2.8 |
| `name` | text | The receptionist's label ("Summer Premium"). | PP-DISCOUNT-S01 |
| `percent` | integer 1–100 | Percentage only. | D07 |
| `status` | enum `ACTIVE`, `CANCELLED` | Cancelled packages stop applying. | PP-DISCOUNT-S01 |
| `cancelled_at` | timestamp, optional | When it stopped. Answers "why did this customer get no discount?" | PP-DISCOUNT-S02 |
| `created_at` | timestamp | Audit. | |

- **Buys:** one rule to explain; no fixed-amount edge cases such as a discount larger than the price.
- **Costs:** no "$20 off" offers. Not asked for.
- **Why cancel instead of delete:** old quotes and bookings name the package they used. The row must stay so they still make sense.
- **No start or end dates:** the SRS says "until that discount programme is cancelled". Dates would add a second way for a discount to end, with nothing asking for it.

### 4.13 `room_discount`

**Why it exists:** PP-DISCOUNT-S01 ("select which policy applies to each room listing").

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `room_id` | key, → `room_listing` | Being the key means **at most one** package per room. | PP-DISCOUNT-S01 |
| `package_id` | → `discount_package` | The chosen package. | PP-DISCOUNT-S01 |
| `assigned_at` | timestamp | Audit. | |

- **Buys:** Discount's data stays in Discount's module (R2); the "one policy per room" rule is enforced by the database.
- **Costs:** a join where a column would do.
- **On cancel:** cancelling a package deletes its rows here in the same transaction, so this table only ever points at active packages.
- **Rejected: a column on `room_listing`.** Makes Property's table carry Discount's data.
- **Rejected: many packages per room.** Then we would need a rule for combining them. The SRS says "which policy applies", singular.

### 4.14 `provider_payment_account`

**Why it exists:** PP-MONEY-M01 is a **direct customer-to-provider** payment, so CP must be told who to pay. The quote returns the payee (D03). PP-MONEY-M02 has the provider pay the customer back "from its payment account".

**How the account gets here: "Connect with PayPal"** (decided 27 Nov). The receptionist never types a PayPal email; PayPal tells us which account it is.

1. On the profile page the receptionist clicks **Connect PayPal**.
2. We send them to PayPal's sign-in page (Log in with PayPal), with a one-time `state` value saved in Redis (§2.1).
3. They sign in to PayPal and agree to share their account details.
4. PayPal sends them back to our public address with a one-time code. We check the `state`, swap the code for PayPal's answer, and read the account's merchant ID and email.
5. We save the row. The profile shows "PayPal connected: name@example.com" and a **Disconnect** button.

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `provider_id` | key, → `provider_account` | One payment account per provider. | PP-MONEY-M01 |
| `paypal_merchant_id` | text, unique | PayPal's permanent ID for the account. **Sent in the quote as the payee**, so CP's payment goes straight to it. Never changes, unlike an email. Unique, so one PayPal account cannot be connected to two providers by mistake. | PP-MONEY-M01, D03 |
| `paypal_email` | text | The account's email **as PayPal reports it**. Shown to the receptionist so they can see which account is connected. Not used for payment. | PP-MONEY-M01 |
| `connected_at`, `updated_at` | timestamp | When it was connected and last re-connected. | |

- **Buys:**
  - No typos: a mistyped email that belongs to a stranger would silently send customers' money to them, and nobody would notice. PayPal confirms the account instead.
  - The payee is PayPal's ID, which matches the `payeeMerchantId` CP already proposed in contract v0.3.
  - We store no PayPal passwords or tokens. The PayPal answer is used once to read the account, then thrown away.
- **Costs:**
  - One more sign-in flow to build (two pages and one redirect).
  - PayPal must be able to send the user back to us, so the return address must be our public HTTPS address (D22). **It is tested on staging only, with the PayPal sandbox app's credentials** kept in environment variables. For local development, seed data adds a ready-made row with a sandbox merchant ID.
  - A provider with no row cannot be booked. Search hides them, and the profile page shows "Connect PayPal to receive bookings".
- **Disconnect:** deletes the row. Existing bookings are unaffected: they were already paid.
- **Why its own table, not a profile column:** it is Payment's data (R2), and it keeps money details out of the public profile (BE-M05).
- **Rejected: typing the PayPal email.** Simplest, but a typo can pay a stranger, silently.
- **Rejected: PayPal partner onboarding** (the marketplace sign-up that lets a platform act for each seller). It needs PayPal to approve us as a partner, which a student project can't count on.
- **Known limit (say this in the interview):** return payouts are sent from our one platform sandbox account acting for the provider. Sending from each provider's own account would need partner onboarding (rejected above).
- **[CHECK] for the S5 owner:** confirm in the PayPal sandbox which sign-in scope returns the merchant ID (payer ID) and that the Orders API accepts it as the payee.

### 4.15 `pms_subscription`

**Why it exists:** PP-PMS-S01 ($200 per year through the payment provider; store and show status and active period on the profile page).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Row identity. | |
| `provider_id` | → `provider_account` | Whose plan. | PP-PMS-S01 |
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
- **Out of scope:** cross-squad data sharing (PP-PMS-S02) is on the skip list (S10). This table only records the entitlement.

### 4.16 `shedlock` (stretch S04)

**Why it exists:** with two backend copies (PP-BOOK-U01), each would run the timed jobs (notice retries, payout safety check). This table lets only one run each job at a time.

| Field | Type | Why it's there |
|---|---|---|
| `name` | text, key | The job's name. |
| `lock_until` | timestamp | The lock frees itself if a copy crashes mid-job. |
| `locked_at`, `locked_by` | timestamp, text | Which copy ran it, for debugging. |

- **Buys:** no double-sent notices, no double payout checks.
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
| `membership_tier` | enum `STANDARD`, `PREMIUM` | What CP said at quote time. Decides the discount. | D25, PP-DISCOUNT-S02 |
| `provider_id`, `branch_id`, `room_id` | UUID (no link) | What is being held. Plain IDs because the room is in another database. | D11 |
| `check_in`, `check_out` | date | Property-local dates. | D29 |
| `room_quantity`, `adults`, `children` | integer | Checked here: `rooms ≤ adults + children`. | PP-BOOK-S02 |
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
- **Costs:** one extra request before payment; expired quotes pile up (small rows; a weekly clean-up removes unused ones older than 30 days).
- **A live hold is:** `consumed_at` empty and `expires_at` in the future.
- **One live hold per customer per room:** a new quote from the same customer for the same room ends their earlier unused one (sets its `expires_at` to now), under the same per-room lock. Otherwise refreshing the checkout page would hold the room several times over.
- **Paid, but the room is gone (D04):** if CP sends a booking after the hold expired and the room was taken meanwhile, no booking is created. PP starts a return payout linked to the quote (5.3) and replies `409 ROOM_NOT_AVAILABLE` with the payout reference.
- **The payee is not stored on the quote.** It is read from `provider_payment_account` when the quote is answered.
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
| `customer_id` | text | CP's customer. | PP-BOOK-S01 |
| `customer_email`, `customer_phone`, `customer_country` | text | So the receptionist can contact the guest. Supplied by CP with the booking. | PP-BOOK-S01 ("accept customer details") |
| `payout_email` | text | Where a return payout is sent. | PP-MONEY-M02 |
| `provider_id`, `branch_id`, `room_id` | UUID (no link) | Who and what. Used for the receptionist's lists and availability. | PP-ROOM-M02, D11 |
| `provider_name`, `branch_name`, `branch_address`, `room_name` | text | **Copied at booking time.** The booking stays readable after the room is archived or renamed. | PP-ROOM-S04, R4, D18 |
| `check_in`, `check_out` | date | The booking period. Also what CP uses for review eligibility. | PP-BOOK-S01, D15 |
| `room_quantity`, `adults`, `children` | integer | The order. | PP-BOOK-S02 |
| `total_paid`, `discount_amount`, `currency` | integer cents, char(3) | What was paid. Copied from the quote. | D18 |
| `payment_reference` | text, unique | PayPal's capture ID. Unique, so one payment cannot pay for two bookings. | PP-MONEY-M01, D19 |
| `payer_order_id` | text | CP's order reference. | PP-BOOK-S01 ("order information") |
| `status` | enum `PENDING`, `CONFIRMED`, `CANCELLED` | Reservation state only. | E07, PP-MONEY-M03 |
| `cancelled_by` | enum `CUSTOMER`, `RECEPTIONIST`, optional | Who cancelled. | D06 |
| `cancel_reason` | text, optional | Free text from whoever cancelled. | D06 |
| `decided_at` | timestamp, optional | When it was approved or cancelled. | PP-MONEY-S01 |
| `workflow_archived_at` | timestamp, optional | Receptionist hid it from the work list. Not a cancellation. | PP-ROOM-M02, E11 |
| `created_at`, `updated_at` | timestamp | "Newest pending first"; audit. | PP-ROOM-M02 |

- **Buys:**
  - A booking is a complete receipt on its own. It needs nothing from the main database to be displayed.
  - Three unique fields (`quote_id`, `request_id`, `payment_reference`) make double-booking by retry impossible at the database level (D19).
  - "Cancelled, money-back failed" is easy to show because money-back is its own record (E07).
- **Costs:**
  - Copied names go stale if the provider renames. That is intended: the booking shows what was booked.
  - No database link to the room. The Booking module must check the room exists (through Property) when the quote is made.
- **Not stored, on purpose:**
  - **Payment status.** A booking is only created after payment succeeded (PP-MONEY-M01), so it is always "paid". A field that can only hold one value explains nothing (E07).
  - **Review eligibility.** It is derived: status `CONFIRMED` and today (at the property) is on or after `check_in`. CP works it out from the booking list (D15).
  - **Automatic expiry.** Pending bookings never expire (PP-BOOK-S02). Only the 15-minute quote hold does.
- **Pending and confirmed bookings both reserve rooms** (PP-BOOK-S02). Cancelled ones do not.
- **"Rejected" is not a separate status.** A receptionist turning down a pending booking is `CANCELLED` with `cancelled_by = RECEPTIONIST`, and the customer is paid back the same way (D06).
- **Rejected: one combined status** such as `CANCELLED_REFUND_FAILED`. The combinations multiply.

### 5.3 `return_payout`

**Why it exists:** PP-MONEY-M02 (a **separate** provider-to-customer payout, not a refund of the original payment); PP-MONEY-M03 (pending, failed or succeeded; failure cause; keep both references); D04 (pay back a customer whose booking could not be made).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | `US-`/`CA-` + UUID, key | Sent to PayPal as our own reference, so PayPal's notice comes back carrying it and the prefix tells us which database. | D05, E09 |
| `quote_id` | → `price_quote` | **Required.** Every payout traces back to a quote, whether a booking was made or not. | D04 |
| `booking_id` | → `booking`, optional | The cancelled booking. Empty when the booking could not be made (room gone after payment). | PP-MONEY-M02, D04 |
| `payment_reference` | text | The customer's original PayPal payment being returned. Copied, because with no booking there is nowhere else to read it from. Also lets a retried failed booking find its existing payout instead of paying twice. | PP-MONEY-M03, D04, D19 |
| `payout_email` | text | Where the money goes. Copied for the same reason. | PP-MONEY-M02 |
| `attempt_no` | integer | 1, 2, 3… One row per try. Unique with `quote_id`. | E08 |
| `amount`, `currency` | integer cents, char(3) | Full amount (D06). Stored anyway so the record stands alone. | D06 |
| `paypal_batch_id` | text, optional | PayPal's reference for the payout. "Its own reference". | PP-MONEY-M02 evidence |
| `status` | enum `PENDING`, `SUCCEEDED`, `FAILED` | The actual outcome. | PP-MONEY-M03 |
| `failure_cause` | text, optional | PayPal's reason, passed on to CP. | PP-MONEY-M03 |
| `created_at`, `updated_at` | timestamp | When sent; when the result arrived. | |

- **Buys:**
  - every attempt and its failure reason is kept, so a retry never erases the evidence;
  - one table covers both reasons to pay back: a cancellation and a booking that failed after payment.
- **Costs:** one more table; "the current payout" means "the latest attempt"; two copied fields.
- **Changed 27 Nov (team review):** `booking_id` was required, which left the D04 case with nothing to attach to.
- **Rejected: save a cancelled "booking" for the failed case.** It would keep `booking_id` required, but a booking that never happened would show up in the receptionist's lists and in CP's booking list.
- **Why no table for PayPal's notices:** handling a notice is "set the status if it is still `PENDING`". Doing that twice changes nothing, so repeats are harmless and need no memory of their own. We still check PayPal's signature on every notice (D05).
- **Safety net:** a timed job asks PayPal once about any payout still `PENDING` after 10 minutes (D05).
- **Rejected: columns on the booking** (E08). A retry would overwrite the first failure.

### 5.4 `outgoing_message`

**Why it exists:** D20 (save, then retry); PP-MONEY-M03 (report actual outcomes to CP); PP-MONEY-S01 (notify CP when a room is booked or cancelled).

| Field | Type | Why it's there | Source |
|---|---|---|---|
| `id` | UUID, key | Sent as the notice's unique ID, so CP can ignore repeats. | D20 |
| `type` | enum `BOOKING_CONFIRMED`, `BOOKING_CANCELLED`, `PAYOUT_UPDATED` | What happened. | PP-MONEY-M03 |
| `quote_id` | → `price_quote` | **Required.** What it is about, even when no booking exists (payout news for a failed booking). | D04, PP-MONEY-M03 |
| `booking_id` | → `booking`, optional | The booking, when there is one. | |
| `payload` | JSON | The exact message, fixed at the moment of the event. | D18 |
| `attempts` | integer | How many tries so far (max 10). | D20 |
| `next_attempt_at` | timestamp | When to try again (10 s, 30 s, 1 min…). | D20 |
| `sent_at` | timestamp, optional | Set when CP answers "got it". | D20 |
| `last_error` | text, optional | Why the last try failed. | TW-S04 (blocker evidence) |
| `created_at` | timestamp | Order of events. | |

- **Why it lives in the booking database, not the main one:** the notice is written **in the same transaction** as the status change it reports (R3). Either both are saved or neither is. If the notice were in the main database, a crash between the two saves could confirm a booking and never tell CP.
- **Buys:** no lost notices, even if CP or our backend restarts mid-demo.
- **Costs:** the retry job looks in both booking databases; CP may see a notice twice and must ignore repeats by `id`.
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
| PayPal notices | Not kept | Handling them twice is harmless. |
| Partner passes (D21) | Signing keys in configuration | Passes are checked by signature, not looked up. |
| Live-update subscriptions (S09) | In the live connection | They exist only while the browser is connected. |

---

## 7. Rules the Database Enforces

These are true no matter what the code does. Each one is a sentence for the interview.

| Rule | How |
|---|---|
| No two accounts share an email, phone or Google identity | Unique on each |
| A provider has exactly one profile | Profile's key is the account's key |
| A room cannot have the same amenity twice, or an unknown amenity | Two-part key; link to `amenity` |
| A room has at most one discount package | `room_discount` key is the room |
| A branch can only be in a seeded city | Link to `city` |
| One quote makes at most one booking | Unique `booking.quote_id` |
| One CP request makes at most one booking | Unique `booking.request_id` |
| One payment pays for at most one booking | Unique `booking.payment_reference` |
| Every payout traces back to a quote, and attempts are numbered without gaps or repeats | `return_payout.quote_id` required; unique (`quote_id`, `attempt_no`) |
| A provider has at most one payment account, and a PayPal account is connected to at most one provider | `provider_payment_account` key is the provider; unique `paypal_merchant_id` |
| One PayPal payment activates at most one PMS year | Unique `pms_subscription.paypal_order_id` |
| A notice is saved if and only if the change it reports is saved | Same transaction, same database |
| Two customers cannot both take the last room | Quote creation takes a per-room lock in the booking database, then counts bookings and live holds (D11) |

**The per-room lock:** rooms live in the main database, so there is no room row to lock in the booking database. We use PostgreSQL's advisory lock on the room ID for the length of the transaction. It needs no table and frees itself when the transaction ends.

---

## 8. Feature Coverage

Every feature group in the PP SRS, and the entities that carry it (M1-P01).

| Feature group | Entities | Outside PostgreSQL |
|---|---|---|
| 2.1 Registration | `provider_account` (incl. activation link), `country` | Email service |
| 2.2 Login and sessions | `provider_account`, `refresh_token` | Redis: login; Google (S07) |
| 2.3 Profile | `provider_profile`, `provider_account` | File store: R2 (logo) |
| 2.4 Rooms, images, classification | `branch`, `city`, `room_listing`, `room_image`, `amenity`, `room_amenity`, `archived_room_listing`; `booking` (workflow lists) | File store: R2 |
| 2.5 Search | `room_listing.search_text`, `room_amenity`, `provider_profile`, `branch`, `city`; `booking` + `price_quote` (availability) | Redis: cache (ratings) |
| 2.6 Reservations and money | `price_quote`, `booking`, `return_payout`, `outgoing_message`, `provider_payment_account` | PayPal; CP |
| 2.7 Rating statistics | none | CP; Redis: cache |
| 2.8 Discounts | `discount_package`, `room_discount`; copied into `price_quote` | |
| 2.9 PMS subscription | `pms_subscription` | PayPal |
| 2.10 Event recommendations | `provider_profile`, `branch`, `city`, `room_listing` (read only) | CP; Redis: cache; live connection |
| S04 Backup backend | `shedlock` | Render router |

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
| 7 | `country` gains `dial_code`, `is_service_country` | Phone validation; residence list vs service countries. |
| 8 | `booking` gains `request_id`, `request_hash`, contact fields, `payout_email`, `payer_order_id`, `decided_at`, `cancel_reason` | D19, D06, CP's accepted proposals. |
| 9 | `price_quote` stores `nightly_price`, `discount_percent`, `subtotal`, `discount_amount` | "Locked at quote" must be visible in the data (D07). |
| 10 | `archived_room_listing` keeps amenities and images as JSON snapshots | No archive tables for child rows. |
| 11 | `return_payout` gains `attempt_no`; its ID carries the country prefix | Retries; routing PayPal's notice. |
| 12 | `return_payout` is owned by Booking, not Payment | Same transaction as cancellation; only Booking knows shards. |
| 13 | New `provider_payment_account`, filled by "Connect with PayPal" | The quote must name who CP pays (PP-MONEY-M01). The draft had nowhere to keep it. Connecting through PayPal avoids typos paying a stranger. |
| 14 | `activation_token` table replaced by two fields on `provider_account` | Team review, 27 Nov: one live link per account, no history needed (R1). |
| 15 | `return_payout` gains required `quote_id`, `payment_reference`, `payout_email`; `booking_id` becomes optional | Team review, 27 Nov: D04's "paid but room gone" case has no booking to attach the payout to. |
| 16 | `outgoing_message` gains required `quote_id`; `booking_id` becomes optional | Same reason: payout news for a failed booking must still reach CP. |
| 17 | Logo and room image files move from a folder volume to Cloudflare R2 (no table change) | 29 Nov: on Render the two backend instances cannot share a disk (A09, A17). |

---

## 10. Open Items

| Item | What could change | Blocked on |
|---|---|---|
| **D08 Branches in search** | If results are one row per branch: no table changes, but `search_text` and the search query group by branch, and event top-two returns one branch per provider. | Team, due 28 Nov |
| **D16 Rating statistics** | Nothing in PostgreSQL. Changes the shape of the cached answer only. | Team, due 28 Nov |
| **D14 Comments in search** | If we give in to CP's literal reading of PP-SEARCH-S02: still nothing stored; comments ride in the rating cache. | Team / CP |
| **Lockout length** | PP-LOGIN-M02 asks us to document it. Proposal: 15 minutes, in Redis. No table change. | Team |
| **Live messages with two backend copies (S04 + D23 + S09)** | CP's live connection sits on one backend copy, but the event or booking update may arrive at the other. Proposal: both copies pass live messages through Redis publish/subscribe (§2.1), so whichever copy holds the connection delivers it. No table change. | Team (S3, S4) |
| **Second payout attempt** | Who starts attempt 2 after a failure. Proposal: the receptionist presses "try again" on the booking; no automatic retry, so money is never sent twice by a job. | Team (S5) |
| **Notice still unsent after 10 tries** | Proposal: it stays in the table marked failed and shows on a small "unsent notices" list; CP can always re-read the truth with the booking list. | Team (S5) |
| **Search when CP is down and the rating copy is empty** | Proposal: return results with rating `null` rather than fail the search. | Team (S3) |
| **Login Redis restarts** | Handled: it saves to disk, so the blacklist and lockouts survive a restart (§2.1). If the file were lost, a logged-out access token could work until it expires (at most 15 min); refresh tokens are in PostgreSQL and stay revoked. | Team (S1) to confirm |
| **Hold length, quote clean-up, image limits** | Settings, not schema: 15 min, 30 days, 10 images / 5 MB. | None |
