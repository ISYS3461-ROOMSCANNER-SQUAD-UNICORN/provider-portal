# RoomScanner Provider Portal: Milestone 1 Design Report


## 1. Cover

| | |
|---|---|
| **Subsystem** | Provider Portal (PP) of RoomScanner |
| **Squad** | Squad Unicorn · GitHub organisation `ISYS3461-ROOMSCANNER-SQUAD-UNICORN` |
| **Team** | Provider Portal team. Partner team: Customer Portal (CP) |
| **Members** | Luong Anh Huy (`LAnh-Huy`), S1 Accounts, Security & PMS · Nguyen Dinh Song An (`s4053653`), S2 Rooms, Branches & Discounts · Nguyen Dinh Lam (`XwolveX`), S3 Search, Ratings & Events · Huynh Quang Dong (`quangdong26`), S4 Booking · Nguyen Phan Duc Anh (`billybean93`), S5 Payments & Cancellation |
| **Date** | 4 Dec 2026 (Milestone 1 submission) |
| **Level chosen** | Medium in every requirement group |
| **Backend** | Modular monolith (BE-M01–M08): Spring Boot 3 with Spring Modulith, PostgreSQL, Redis (A01, A02) |
| **Frontend** | Modularized components (FE-M01–M03): React with Vite (A12, A13) |
| **Deployment** | Render, every part as its own Docker service (DEP-M01/M02, A17); public HTTPS from Render (D22) |
| **Integration** | Authorized partner REST plus one live socket message (INT-M01–M03, PP-EVENT-M01) |
| **Service countries** | USA and Canada. All prices in USD (D01). |

**Stretch items included** (beyond Medium; details in section 8):

| ID | Item | Requirement |
|---|---|---|
| S02 | Teamwork at Ultimo level | TW-U01–U06 |
| S03 | JSON example for every contract endpoint | TW-U04 |
| S04 | Backup booking backend (two backend copies) | PP-BOOK-U01 |
| S06 | Refresh tokens | PP-LOGIN-U02 |
| S07 | Google sign-in | PP-REG-U01/U02, PP-LOGIN-U01 |
| S08 | PayPal webhook for payout status (now core work, D05) | PP-MONEY-M03 |
| S09 | Live booking updates on the receptionist's screen | none (ungraded extra) |

**Not included:** S05 headless UI (FE-U01/U02), and everything on the skip list S10 (Kafka, microservices, five machines, escrow, split account databases, cross-squad PMS sharing).

**Words used in this report:**

| Word | Meaning |
|---|---|
| Module | One part of the backend that owns one business area and its tables |
| Shard | One of several databases that each hold part of the same kind of data |
| Cache | A short-lived copy of data, kept to avoid asking for it again |
| Pass | A short-lived signed token that proves which system sent a request (D21) |
| Render router | Render's built-in entry point: gives each public service an HTTPS address and spreads requests across backend instances (D22) |
| Quote | A saved price that also holds the rooms for 15 minutes (D03, D04) |
| Notice | A message PP sends to CP about a booking change (D20) |

---

## 2. System Overview

**What PP does.** PP is where accommodation providers run their business on RoomScanner. It owns providers, branches, rooms, search results, reservations, discounts, return payouts and the provider's PMS subscription (PP SRS §2.1–2.10).

**Who uses it.**

| User | How | What for |
|---|---|---|
| Receptionist (one account per provider, PP-REG-S01) | PP website | Register, log in, manage branches and rooms, approve or cancel bookings, set discounts, view rating statistics, pay the PMS subscription |
| CP backend (on behalf of customers) | Partner REST and one live connection | Search, room details, quotes, bookings, cancellations, booking lists, event suggestions |

**What PP exchanges with other systems.**

| With | PP provides | PP consumes | Channel | Source |
|---|---|---|---|---|
| Customer Portal | Search, rooms, quote, booking, cancellation, booking list, event top-two | Rating summaries, rating statistics; CP receives our booking notices | HTTPS REST with signed passes; STOMP over WebSocket for event suggestions | INT-M01–M03, D21, D23 |
| PayPal sandbox | n/a | Check a captured payment; send a return payout; receive payout result by webhook; collect the PMS fee | HTTPS REST and webhook | D02, D05, PP-MONEY-M01–M03, PP-PMS-S01 |
| Email service | n/a | Send activation emails | SMTP (assumed; the docs do not name the protocol) | PP-REG-S03, A10 |
| Google | n/a | Sign-in identity | OAuth sign-in through Spring Security | S07, PP-REG-U01 |

**What PP does not own:** customers, membership, reviews, ratings, events and favourites. CP owns them. PP stores CP's customer ID only (R5, PP-RATING-S01, PP-EVENT-S01).

![System context](diagrams/system-context.drawio.png)


---

## 3. Data Model

**Source of truth:** [entities-rationale.md](entities-rationale.md). It gives every field, its reason and the rejected alternatives. This section is a summary. If the two differ, entities-rationale.md wins.

![ER diagram](diagrams/entities-erd.drawio.png)

**Squad data model.** The figure below puts our tables and the Customer Portal's in one diagram. Dashed lines are "ID only" links: an ID copied from the other system, with no database link between them (for example `BOOKING_ORDER.pp_booking_id` → `booking.id`). Our half matches the ER diagram above.

![Squad data model (PP and CP)](diagrams/squad-data-model.drawio.png)


### 3.1 The eight design rules

| # | Rule | Comes from |
|---|---|---|
| R1 | No requirement, no table. No reason, no field. | M1-D01 |
| R2 | Each table has exactly one owning module. Other modules ask the owner. | BE-M01, BE-M03/M04 |
| R3 | Data that must change together lives in the same database. | One transaction is the cheap way to get "all or nothing" |
| R4 | A booking is a record of what was sold. It copies the facts at sale time and never changes later. | PP-ROOM-S04, PP-DISCOUNT-S02 |
| R5 | What CP owns, we store as an ID only. | PP-RATING-S01 |
| R6 | Short-lived things go in Redis. Things we must explain later go in PostgreSQL. | PP-LOGIN-M04, BE-M08 |
| R7 | Fixed lists are tables or enums, never free text. | PP-ROOM-M01, D09 |
| R8 | The backend keeps nothing in memory between requests. | S04 |

### 3.2 Where data lives

| Store | Holds | Why separate |
|---|---|---|
| Main database (PostgreSQL) | Accounts, profiles, places, branches, rooms, amenities, discounts, PMS subscription, job locks | Small, read-heavy, needed by search. One copy. |
| Booking database: USA (PostgreSQL) | Quotes, bookings, return payouts, outgoing notices for US branches | BE-M07, D27 |
| Booking database: Canada (PostgreSQL) | The same four tables for Canadian branches | BE-M07, D27 |
| Redis: login | Token blacklist, failed-login counters, lockouts, Google sign-in state | PP-LOGIN-M04 asks for a dedicated instance (A07) |
| Redis: cache | Rating summaries from CP, kept 10 minutes | BE-M08, D13, D28. Flushing it never logs anyone out. |
| File store: Cloudflare R2 (outside service) | Logo and room image files. The database stores only the file's key. Both backend instances share it; the website and CP load images by public link. | A09 |

**Why the shard key is the branch's country (D27):**

- A booking belongs to one branch, and a branch never changes country. So no booking ever has to move.
- Every booking request carries the room, so we know the country before we touch a booking database.
- IDs start with `US-` or `CA-`, so the prefix names the database with no lookup (E09).
- **Cost:** a list that spans countries asks both databases and merges the answers.
- **Rejected:** by provider (needs a lookup table, uneven sizes) and by customer (PP does not own customers; receptionist lists would hit every database).

### 3.3 Tables of S1 Accounts, Security & PMS

*Written by the S1 owner (Luong Anh Huy).*

**Slice scope:** Registration, activation, login, lockout, refresh tokens, Google sign-in, provider profile + logo, and annual PMS subscription.  
**Source of truth:** [entities-rationale.md](entities-rationale.md) (§2.1, §3, §4.3–4.6, §4.15, §7, §8) and [entities-erd.drawio.png](diagrams/entities-erd.drawio.png).  
**27 Nov data-model update:** The `activation_token` table was removed; the activation link is now stored as `activation_token_hash` and `activation_expires_at` directly on `provider_account`.

---

#### 1. Tables Owned by S1 (Main PostgreSQL Database)

##### `provider_account` (Auth module)

Holds the provider's login identity (`id`, `email`, `phone`, `country_of_residence`, `company_name`, `address`, `password_hash`, `auth_provider`, `google_subject`, `status`, `activation_token_hash`, `activation_expires_at`, `created_at`, `updated_at`). It exists because the SRS requires one account per accommodation provider, used by the receptionist, with login credentials kept separate from public profile details. It links to `country` (via `country_of_residence`) and is referenced by `refresh_token`, `provider_profile`, `pms_subscription`, and (in other slices) `branch`, `discount_package`, and `provider_payment_account`.

- **SRS features:** §2.1 Registration (`PP-REG-S01`–`S04`, `M01`–`M03`, `U01`–`U02`), §2.2 Login & sessions (`PP-LOGIN-S01`–`S02`, `M01`–`M04`, `U01`–`U02`), §2.3 Profile contact edits (`PP-PROFILE-S01`). *(Read by §2.5 Search in S3 for `company_name`.)*
- **Google sign-in (S07, `PP-REG-U01`/`U02`):** `auth_provider` (`LOCAL` or `GOOGLE`) records how the account signs in. Google accounts are looked up by `google_subject` (Google's permanent user ID, which never changes even if the user's Gmail address does), start with `status = ACTIVE` (no activation email needed), and leave `password_hash` `NULL`—making local-password login impossible by construction. Google sign-in is refused if the email already belongs to a password account; we do not automatically link the accounts. Half-finished Google sign-ups are held in a short signed pass until required fields are submitted, so no incomplete rows exist.
- **Activation link (27 Nov change):** `activation_token_hash` (SHA-256 hash, never the raw token) and `activation_expires_at` (24 hours) hold the single active link. Resending overwrites both fields (invalidating the old link); activation sets `status = ACTIVE` and clears both.
- **Choice made vs. rejected:** We separated `provider_account` from `provider_profile` (E01) and placed `auth_provider` + `google_subject` directly on `provider_account` (with no `role` column, as every account has the single role `PROVIDER`). We rejected a single wide account/profile table (mixes `password_hash` with public data) and a separate `sso_identity` table (unnecessary for a single SSO provider), as well as a separate `activation_token` table (only added unused link history) or storing activation links in Redis (a restart would strand unactivated accounts).

##### `refresh_token` (Auth module, Stretch S06)

Holds long-lived (7-day), single-use session refresh tokens (`id`, `account_id`, `token_hash`, `expires_at`, `revoked_at`, `created_at`). It exists so both local and Google SSO sessions can renew short-lived (15-minute) JWE access tokens without re-entering credentials (`PP-LOGIN-U02`) while supporting logout and reuse detection (`PP-LOGIN-M03`). It links to `provider_account` (via `account_id`).

- **SRS features:** §2.2 Login & session handling (`PP-LOGIN-U02`, `PP-LOGIN-M03`).
- **Choice made vs. rejected:** We store hashed refresh tokens in PostgreSQL so active sessions survive a Redis restart and a reused (potentially stolen) token can revoke all of the account's refresh rows. We rejected keeping refresh tokens only in Redis (a flush would log everyone out, and `PP-LOGIN-M04` reserves the dedicated login Redis for revocation checks). Access tokens themselves are stateless JWEs and are not stored in the database.

##### `provider_profile` (Profile module)

Holds the provider's public accommodation profile (`account_id`, `category`, `description`, `logo_path`, `updated_at`). It exists to represent the four SRS provider categories (`RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY`), public description, and resized/compressed 256×256 logo (`PP-PROFILE-M01`) outside the registration form and login table. It links 1:1 to `provider_account` (its primary key `account_id` is also its foreign key).

- **SRS features:** §2.3 Provider profile management (§2.3 intro, `PP-PROFILE-S01`, `PP-PROFILE-M01`). *(Read by §2.5 Search and §2.10 Event recommendations in S3.)*
- **Choice made vs. rejected:** We used `account_id` as a shared primary/foreign key to enforce "exactly one profile per account" in the schema, stored `category` at the provider level (matching SRS §2.3 and `PP-ROOM-S06`), and stored logo files in Cloudflare R2 with only the file key (`logo_path`) in PostgreSQL (A09). We rejected a separate surrogate key (needs an extra unique constraint) and storing image binaries in the database (bloats backups and queries).

##### `pms_subscription` (Payment module)

Holds one row per $200/year PMS subscription purchase (`id`, `provider_id`, `amount`, `currency`, `paypal_order_id`, `status`, `period_start`, `period_end`, `created_at`). It exists to record the PayPal payment (`PENDING`, `ACTIVE`, `FAILED`) and display the provider's subscription status and active period on the profile page (`PP-PMS-S01`). It links to `provider_account` (via `provider_id`). *(Cross-squad PMS data sharing, `PP-PMS-S02`, is out of scope per S10.)*

- **SRS features:** §2.9 Provider paid PMS subscription (`PP-PMS-S01`).
- **Choice made vs. rejected:** We derive expiration at query time (`status = ACTIVE` and `period_end >= today`) rather than storing an `EXPIRED` status, which we rejected because it would require a scheduled job to flip statuses and would be stale until that job ran.

---

#### 2. Database-Enforced Rules (Rationale §7)

| Rule | Enforced in PostgreSQL by |
|---|---|
| No two accounts share an email, phone, or Google identity | `UNIQUE` constraints on `provider_account.email` (lower-cased), `phone`, and `google_subject` |
| Activation token hashes are unique | `UNIQUE` constraint on `provider_account.activation_token_hash` |
| Country of residence is a valid seeded country | Foreign key `provider_account.country_of_residence → country(code)` |
| A provider has exactly one profile | `provider_profile.account_id` is both `PK` and `FK → provider_account(id)` |
| Refresh tokens are unique and belong to an account | `UNIQUE` on `refresh_token.token_hash`; `FK account_id → provider_account(id)` |
| One PayPal payment activates at most one PMS year | `UNIQUE` on `pms_subscription.paypal_order_id`; `FK provider_id → provider_account(id)` |

---

#### 3. What Lives in Login Redis Instead of a Table (`PP-LOGIN-M02`, `PP-LOGIN-M04`)

Short-lived security state lives in a **dedicated `Redis: login` instance** configured with append-only persistence (survives restarts) and `noeviction` (never drops keys, so a revoked token cannot be resurrected):

- **`revoked:{tokenId}` = `1`** (TTL: remaining JWE lifetime, max **15 min**): Access-token blacklist written on logout and checked on every authenticated request (`PP-LOGIN-M03`/`M04`).
- **`login-fail:{accountId}` = count** (TTL: **60 s** from first failure): Tracks wrong-password attempts per account so email and phone failures share the same 5-attempt limit (`PP-LOGIN-M02`).
- **`lockout:{accountId}` = `1`** (TTL: **15 min**): Written on the 5th failure within 60 s and checked before password verification. **Lockout & recovery policy (`PP-LOGIN-M02`):** the account is locked for **15 minutes** and unlocks automatically when the key expires.
- **`oauth-state:{state}` = return target** (TTL: **10 min**): Stores Google SSO state outside backend memory so either backend copy can complete the callback (S04, S07).

If `Redis: login` is unavailable, authenticated requests and logins fail closed with `503` ("temporarily unavailable") rather than guessing revocation status. *(Partner passes, D21, are also not stored in a table; they are verified by signature using configured public keys.)*

### 3.4 Tables of S2 Rooms, Branches & Discounts

*Written by the S2 owner (Nguyen Dinh Song An).*

Data model explanation: tables for Rooms, Branches, Discounts

#### 1. Module: Property
The tables in this section are managed by the backend `Property` module

##### country
---

This table is a list of countries containing the fields:
- `code`: abbreviated country code
- `name`: full country name
- `dial_code`: phone number prefix of the country
- `is_service_country`: true if country is one of the chosen countries for service

This table exists due to country of residence being a selectable list requirement for provider account registration (PP-REG-S04). It links to the tables: `provider_account`, `city`

****Supporting features:****
- Provider Account Registration (SRS 2.1)

****Design choices:****
- ***Separate country code and name.*** The country `code` serves as a short value for other tables to reference. Country `name` field is separate as mentioned in PP-REG-S04.
- ***Rejected: an enum in code.*** Residence needs every country; an enum of 250 values is worse than a table.

##### city
---
This table is a list of cities containing the fields:
- `id`: Unique ID number for each city entry
- `country_code`: Shortened code of the country the city is in, references the country table.
- `name`: Full name of the city
- `time_zone`: The time zone the city is in, e.g. America/New_York

This table's main purpose is being the city list that properties (branches) are located in (PP-ROOM-S01), supporting search functionalities (PP-SEARCH-S01) and event city-specific provider request from CP (PP-EVENT-S02). It links to the tables: `branch`, `country`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)

**Design choices**
- ***Rejected:*** free text on the branch. Breaks search and event matching.

##### branch
---
This table is a list of branches (properties) of the providers, containing the fields:
- id: ID of branch
- provider_id: ID of branch's provider
- address: Address of the branch
- city_id: ID of city the branch is in
- name: Specific branch name to distinguish from others under the same provider
- created_at: time branch info is added, for auditing

This table exists to hold the list of branches (properties) that providers add to the system (PP-ROOM-S01). It links to the tables: `provider_account`, `city`, `room_listing`, `archived_room_listing`, `booking`, `price_quote`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)

**Design choices:**
- **No `country` field**: Since each `city` entry already references the `country_code` it is in, `branch` does not need to store this.

**Enforced database rules:**
- A branch can only be in a seeded city - Link to `city` with 1 `city_id` field

##### room_listing
---
This table is a list of room_listings of the branches for booking, containing the fields:

- `id`: ID of the listings
- `branch_id`: ID of the branches the listings are linked to
- `name`: A listing name to show to customer
- `bed_type`: type of bed in a listing (BUNK, SINGLE_TWIN, DOUBLE)
- `quantity`: Number of identical rooms of the same listing type
- `price_per_night`: Price to book a room in a listing per night
- `currency`: always 'USD' as agreed
- `description`: Optional description that providers can add to the listing
- `search_text`: Text containing keywords for full text search from CP
- `created_at`: time listing info is added, for auditing
- `updated_at`: time listing info is updated, for auditing

This table exists for providers to manage their room listings in each of their property branch, satisfying the room resources requirement (PP-ROOM-S02, PP-ROOM-S03). It links to the tables: `branch`, `room_image`, `room_amenity`, `room_discount`, `booking`, `price_quote`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)
- Room search services for Accommodation Provider and Customer Portal (SRS 2.5)

**Design choices:**
- **Available quantity not stored:** It depends on the dates asked for, so it is calculated. A stored number would be wrong for every other date range.
- ***Rejected:*** 1 row per physical room, not required, redundant for identical rooms that is current just the `quantity` field.
- ***What happens to a deleted room listing?*** 
Deleted room listings are moved to the `archived_room_listing` table to be excluded from searches while also as a snapshot for log keeping. (PP-ROOM-S04)

##### room image
---
This table is a list of image paths to images for each room listing, containing the fields:
- `id`: ID of the image
- `room_id`: ID of the room listing the image captures
- `file_path`: The path/link to the image file
- `sort_order`: Order in which the image is organized

This table exists to allow providers to add multiple room images to their listings, satisfying the requirement (PP-ROOM-S05). It links to the tables: `room_listing`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)
- Room search services for Accommodation Provider and Customer Portal (SRS 2.5)

**Design choices:**
- ***Rejected***: Storing images in database. This bloats back-ups and slows queries. 

- ***Where image files live?***
They are stored in Cloudflare R2, the table only stores the path.

##### amenity
---
This table is a list of fixed room amenities, containing the fields:
- `code`: the amenity codes, including FREE_WIFI, KITCHEN, WASHING_MACHINE, PETS_ALLOWED, PRIVATE_BATHROOM, AIR_CONDITIONING, DISABLED_FACILITIES
- `label`: PP's own text label for each code

This table exists to store the required amenities (PP-ROOM-S06). It links to the tables: `room_amenity`

**Supporting features:**
- Room resources, images and classification (SRS 2.4)
- Room search services for Accommodation Provider and Customer Portal (SRS 2.5)

**Design choices:**
- ***Table entry instead of enum:*** Since this list can expand, having a table is easier for making changes

##### room_amenity
---
This table shows what amenities each room listing has, containing the fields:
- `room_id`: ID of a room listing
- `amenity_code`: Code of the amenity the room listing has

This table exists to represent the many-to-many relationship between `amenity` and `room_listing`. It links to the tables: `amenity`, `room_listing`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)
- Room search services for Accommodation Provider and Customer Portal (SRS 2.5)

**Enforced database rules:**
- A room cannot have the same amenity twice, or an unknown amenity - Compound primary key, linked to `amenity` and `room_listing`

##### archived_room_listing
---
This table is a list of room listings that has been archived/deleted, containing the fields:
- `id`: ID of the archived listing
- `branch_id`: ID of branch the room listing is located in
- `name`: A listing name to show to customer
- `bed_type`: type of bed in a listing (BUNK, SINGLE_TWIN, DOUBLE)
- `quantity`: Number of identical rooms of the same listing type
- `price_per_night`: Price to book a room in a listing per night
- `currency`: always 'USD' as agreed
- `description`: Optional description that providers can add to the listing
- `amenities`: List of amenities in JSON form
- `images`: List of room images paths in JSON form
- `created_at`: time listing info is added, for auditing
- `archived_at`: time listing info is archived, for auditing

This table exists to store authorized deleted room listings as required in PP-ROOM-S04. It links to tables: `branch`.

**Supporting features:**
- Room resources, images and classification (SRS 2.4)

Design choice:
- ***Store amenities and images as JSON list:*** In order to preserve references together(PP-ROOM-S04) as static entries in 1 table instead of multiple.
- ***Rejected:*** Deleted tag, since this moves the entry from room_listing to here, the archived listing is already separate from the active ones.

#### 2. Module: Discount
The tables in this section are managed by the backend `Discount` module

##### discount_package
---
This table is the list of discount packages providers create for their applicable listings, containing the fields:
- `id`: ID of the discount package
- `provider_id`: ID of the provider account adding the package
- `name`: Display name for the discount
- `percent`: The discount percentage to apply to the listing price
- `status`: Status of the discount package, including ACTIVE, CANCELLED
- `cancelled_at`: timestamp the package is cancelled, for auditing
- `created_at`: timestamp the package is created, for auditing

This table exists to store the discount packages defined by the providers (PP-DISCOUNT-S01). It links to the tables: `provider_account`, `room_listing`, `price_quote`

**Supporting features:**
- Premium discount packages and room policy selection (SRS 2.8)

**Design choices:**
- ***Why cancel instead of delete?*** Old quotes and bookings name the package they used. The row must stay so they still make sense.

##### room_discount
---
This table is the list of the IDs of discount packages and the room listings they apply to, containing the fields:
- `package_id`: ID of a discount package
- `room_id`: ID of the room listing the package is applied to
- `assigned_at`: Timestamp when the package is applied to the room listing

This table exists to represent the many-to-one relationship between `room_listing` and `discount_package` (PP-DISCOUNT-S01), the reason for its existence instead of a field in room_listing is explained in the design choices section below. It links to the tables: `room_listing`, `discount_package`.

**Supporting features:**
- Premium discount packages and room policy selection (SRS 2.8)

**Design choices:**
- ***Rejected***: Many packages per room. Then we would need a rule for combining them. PP-DISCOUNT-S01 says "which policy applies", singular.
- ***Why room_discount belongs to Discount and is not a column of room_listing?*** Lives in `room_discount`, separated by concerns so that it is used by just the Discount module.

**Enforced database rules:**
- A room listing has at most one discount package - `room_discount`'s primary key is the room listing ID

### 3.5 Tables of S3 Search, Ratings & Events

*Written by the S3 owner (Nguyen Dinh Lam).*

S3 covers search, filters, paging, the rating fetch with its 10-minute copy, the rating statistics page, and the event top two over the live connection (M1-D01, M1-P01). **Search, Rating and Event own no PostgreSQL tables.** They read other modules' tables through those modules' interfaces, and Rating owns one Redis cache. Names match the [ER diagram](diagrams/entities-erd.drawio.png).

#### The three modules

**Search** (SRS §2.5: PP-SEARCH-S01/S02/S03, PP-SEARCH-M01/M02) answers CP's SEARCH-01/02/03. It reads `room_listing.search_text`, `room_listing` (`bed_type`, `price_per_night`, `quantity`) and `room_amenity` through **Property**; `branch` and `city` through **Property** for the city match; `provider_profile` (`category`, `logo_path`) through **Profile**; the active package through **Discount**; overall rating and review count through **Rating**; and the free-room count through **Booking**. It owns no tables because every fact it shows already has an owner. A search copy of room data would have to be kept in step with Property on every edit (rationale §3).
*Choice:* one result row per branch, so the city and the rooms always come from the right building (D08, recommendation; still pending). *Rejected:* one row per provider with a list of branches, which makes prices and availability per branch hard to show.

**Rating** (SRS §2.7: PP-RATING-S01, PP-RATING-M01; also PP-SEARCH-S02 and PP-EVENT-S02) gets numbers from CP: RATING-02 for many providers at once (search, event top two) and RATING-01 for the receptionist's statistics page. It owns no tables because CP owns the reviews and calculates the statistics, and PP must not recalculate them (PP-RATING-S01). It owns the Redis cache below.
*Choice:* one batch request per page, kept 10 minutes (D13). *Rejected:* one request per provider every time, which means 20 calls per search page and a broken search whenever CP is down.

**Event** (SRS §2.10: PP-EVENT-S01/S02, PP-EVENT-M01) receives EVENT-01 from CP, finds providers in the event's city through **Property** and **Profile**, ranks them with ratings from **Rating**, and pushes the top 0, 1 or 2 as EVENT-02 over WebSocket/STOMP with the same request ID (D23, D24). Price per night is the cheapest `room_listing.price_per_night` at that branch. It owns no tables because CP owns events and favourites (PP-EVENT-S01), and nothing about a request needs to be kept once the message is sent.
*Choice:* CP sends a normal request, PP replies "accepted", then pushes the answer over a connection that PP runs (D23). *Rejected:* replying on the same socket message, which needs Socket.IO and Spring has no official support for it.

#### How search reads the tables

- **Words and filters (D10):** typed words are matched against `room_listing.search_text`, one indexed column built from room name, bed type, amenity names, provider name, category and city (PP-SEARCH-M01). Values inside one filter combine with OR (Hotel or Resort), and different filters combine with AND (and has `FREE_WIFI` in `room_amenity`). This matches the SRS example "Single Bed Free WiFi Homestay".
- **City:** `branch.city_id` → `city`. Cities are a fixed list, so "Montréal" and "Montreal" match (D09).
- **Paging (D12):** 20 results per chunk with a "next page" token, at most 50.
- **Comments are not returned (D14).** CP already holds them, so sending them CP → PP → CP is a wasted round trip.

#### How "available rooms" is worked out (D11)

Free rooms for the dates asked = `room_listing.quantity` − `room_quantity` of every `booking` with `status` `PENDING` or `CONFIRMED` whose `check_in`–`check_out` overlaps − `room_quantity` of every `price_quote` that is still a live hold (no `consumed_at`, `expires_at` in the future) and overlaps. The checkout day is free. The count runs in the one booking database for the branch's country (D27), through Booking's interface. It is calculated, never stored, because it depends on the dates asked: a stored number would be wrong for every other range.
*Rejected:* a row per room per night. It is a second copy of what bookings and holds already say, and it could not be saved in the same transaction as the booking (rationale §4.8).

#### The rating cache (Redis: cache, owned by Rating)

| Key | One entry holds | Life |
|---|---|---|
| `rating:{providerId}` | Overall rating and review count from RATING-02. Providers with no reviews are cached as `null`, 0, so we don't keep asking. | 10 min |
| `rating-stats:{providerId}` | The full statistics page from RATING-01: overall, Service, Friendliness, Room, and preset feedback counts and percentages | 10 min |

- **Why 10 minutes (D13, D28, BE-M08):** the SRS says rating displays need no real-time updates (§2.7). CP does not tell us when a review changes, so entries simply expire. There is no other invalidation.
- **Why flushing it never logs anyone out:** it is a separate Redis instance from Redis: login, which holds the token blacklist and lockouts. A flush only costs one more call to CP. If the cache is empty and CP is down, search still answers, with rating `null` (rationale §10).
- **Only ratings are cached (D28).** Search results depend on dates, filters and live availability, so a cached page would often be wrong.

#### Why we store no ratings, reviews or events in PostgreSQL

| Thing | Where it really is | Why not in our database |
|---|---|---|
| Reviews, ratings, rating statistics | CP; a 10-minute copy in Redis | PP-RATING-S01/M01: PP must use CP's results. A stored copy would be a second truth. |
| Events and favourites | CP | PP-EVENT-S01: PP does not take over event administration. |
| Event requests | Only in the EVENT-02 message | The request ID is copied into the message; nothing is needed afterwards. |
| Available quantity | Calculated | Depends on the dates asked (D11). |

#### Choices written on #63 (per "If unsure")

- **D08** (branches in search) was settled at the CP meeting on 28 Nov: one result per branch, as this page says. **D16** (rating percentage) was settled at the same meeting: CP calculates each preset option's percentage out of the reviews in that option's star group, because only those reviewers saw the option. Neither changes a table; D16 only changes the numbers inside the cached answer.
- **Data model session (#44):** comments there proposed renaming `room_id` to `room_listing_id`. No acceptance was recorded, so this page keeps the current ER names. Update it if that change is agreed.

Sources: [PP SRS](ProviderPortalSRS_v1.0.pdf) §§2.5, 2.7, 2.10; [rationale](entities-rationale.md) §§2, 2.1, 3, 4.6–4.10, 6, 8, 10; [decisions](decisions.md) D08, D10–D14, D16, D23, D24, D27, D28.

### 3.6 Tables of S4 Booking

*Written by the S4 owner (Huynh Quang Dong).*

S4 covers quotes/holds, booking creation, duplicates, approval, workflow lists, sharding and redundancy (M1-D01, M1-P01). Names match the [ER diagram](diagrams/entities-erd.drawio.png).

#### Tables and design choices

**`price_quote`** (Booking module; SRS §2.6.1–2.6.2, PP-BOOK-S01/S02; §2.8.1, PP-DISCOUNT-S02) stores customer/membership, room, dates, quantities and the fixed price/discount snapshot (D03), using integer cents plus `currency` (E10). `expires_at` is creation time plus 15 minutes; a live hold has no `consumed_at` and a future `expires_at` (D04). `booking.quote_id` references it. `provider_id`, `branch_id`, `room_id` and `discount_package_id` identify main-database records without foreign keys; `customer_id` identifies CP's customer. We chose the booking shard over Redis so holds and bookings share transaction locking and expired quotes remain auditable (E06).

**`booking`** (Booking module; SRS §2.6.1–2.6.2, PP-BOOK-S01/S02, PP-MONEY-M01/M03; §2.4.2, PP-ROOM-M02) stores the authoritative reservation after Payment verifies successful payment. `quote_id` references `price_quote`; `return_payout` and `outgoing_message` reference it through `booking_id`. It preserves contact/stay details, quantities, amounts and `payment_reference`. `provider_name`, `branch_name`, `branch_address` and `room_name` are snapshots: cross-database foreign keys are unavailable, and room renaming/archiving must not rewrite a sale. Receptionist approval changes `status` from `PENDING` to `CONFIRMED` without another charge. We chose separate booking/payout states over combined statuses (E07). Lists use `status` and `created_at`, newest pending first. `workflow_archived_at` hides records without deleting, cancelling or releasing reservations; moving records to another table was rejected (E11).

**`shedlock`** (Common infrastructure; main database; SRS §2.6.3, PP-BOOK-U01; stretch S04) coordinates notice retries and payout safety checks across two backend copies sharing persistent booking data. Primary key `name` identifies the job; `lock_until` records its lease; `locked_at`/`locked_by` identify the holder. There are no business-table foreign keys. Only the holder runs the job while its lease is valid; expiry permits recovery after a crash. We chose PostgreSQL over Redis locks to avoid depending on cache availability.

#### Placement and routing

The Booking data layer places quotes/bookings in separate USA or Canada databases by branch country, then routes IDs by their `US-` or `CA-` UUID prefix (D27, BE-M07, A03, E09). Branch country is stable, avoiding migration. We rejected provider sharding (routing lookup and uneven distribution) and customer sharding (receptionist lists/availability hit every shard). Cross-country lists query both databases and merge results.

#### Integrity and duplicate handling

- Within each booking database, unique `booking.quote_id`, `booking.request_id` and `booking.payment_reference` enforce one booking per quote, request and payment. The foreign key ensures the quote exists.
- The service compares `request_hash`: the same `request_id` with identical content returns the original booking; different content returns `409` (D19). The hash comparison is application logic; uniqueness is enforced by the database.
- Quote creation takes a PostgreSQL transaction-scoped advisory lock on `room_id` before counting overlapping `PENDING`/`CONFIRMED` bookings and live holds (D11). Checkout day is excluded. A new quote replaces the same customer's earlier unused hold for that room under this lock. Pending bookings never automatically expire; only holds do. Requested `room_quantity` must not exceed `adults + children` (PP-BOOK-S02).
- Quote consumption and booking creation are atomic in the same shard. Booking changes and their `outgoing_message` notices are saved in the same transaction (rationale §7).

Sources: [PP SRS](ProviderPortalSRS_v1.0.pdf) §§2.4, 2.6, 2.8; [rationale](entities-rationale.md) §§2–3, 4.16 (`shedlock`; numbered 4.15 in #69), 5.1–5.2, 7–8; [architecture](entities-architecture.md) E06–E11, A03; [decisions](decisions.md) D03, D04, D11, D19, D27.

Session check: [#44](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/provider-portal/issues/44) was reviewed on 2026-11-27. Its comments propose renaming `room_id` to `room_listing_id` and adding `RoomAvailability`; no acceptance was recorded at that check. This report retains the current rationale/ER model and must incorporate any subsequently agreed changes before final approval.

### 3.7 Tables of S5 Payments & Cancellation

*Written by the S5 owner (Nguyen Phan Duc Anh).*

#### Overview

Slice S5 covers how a provider receives payment, how the customer's money is returned after a cancellation, and how the Customer Portal (CP) is told about each outcome (M1-D01, M1-P01). It relies on three tables, named as in the [ER diagram](diagrams/entities-erd.drawio.png):

| Table | Owned by | Stored in |
|---|---|---|
| `return_payout` | Booking module | Booking databases (USA and Canada) |
| `outgoing_message` | Booking module | Booking databases |
| `provider_payment_account` | Payment module | Main database |

#### 1. `return_payout`: returning the customer's money

**Purpose.** When a paid booking is cancelled, the provider must return the money as a *separate* payment to the customer, and PP must report whether it is pending, has failed or has succeeded, with the reason for any failure (PP-MONEY-M02, PP-MONEY-M03, SRS §2.6.2). Each row records one attempt.

**Links.** Every row belongs to a price quote (`quote_id`, required) and, when one exists, to a booking (`booking_id`, optional). A booking may not exist: the customer may have paid just as the last room was taken (D04). For this case the row keeps its own copy of `payment_reference` and `payout_email`.

**Design choice.** One row per attempt, numbered by `attempt_no`, so a second attempt never erases the record of the first failure (E08). We rejected storing the payout as columns on `booking`, since a retry would overwrite the first result and a failed booking would have nowhere to store its payout.

#### 2. `outgoing_message`: notices to the Customer Portal

**Purpose.** PP must tell CP when a booking is confirmed or cancelled, and what happened to a returned payment (PP-MONEY-S01, SRS §2.6.1; PP-MONEY-M03). Each row is one notice, and `type` names the event: `BOOKING_CONFIRMED`, `BOOKING_CANCELLED` or `PAYOUT_UPDATED`. Like a payout, it belongs to a quote and, where one exists, to a booking.

**Design choice.** PP saves the notice first and sends it afterwards, retrying up to ten times with growing gaps (D20). Each notice carries its `id`, so CP can ignore one it has already received. We rejected sending notices directly, because a notice would be lost whenever CP was unavailable.

**Why it sits in the booking databases.** A notice is saved together with the change it reports: either both are saved or neither is. A booking therefore cannot be confirmed without its notice also being saved. Delivery is then retried up to ten times; a notice still unsent after that stays in the table for the team to follow up. The cost is that the retry process must check both booking databases.

#### 3. `provider_payment_account`: where the provider is paid

**Purpose.** Customers pay providers directly through PayPal (PP-MONEY-M01, SRS §2.6.2), so PP tells CP which account to pay in the price quote (D03). The key, `provider_id`, links to `provider_account`, so each provider has at most one account. `paypal_merchant_id` is PayPal's permanent identifier for that account.

**Design choice.** The receptionist adds the account through **Connect with PayPal**: they sign in to PayPal, and PayPal confirms which account it is. We rejected typing a PayPal email address, because one typing error could silently send customers' money to a stranger.

#### 4. Why Booking owns `return_payout`

A cancellation changes three records at once: the booking becomes `CANCELLED`, payout attempt 1 is created as `PENDING`, and a `BOOKING_CANCELLED` notice is created. These must succeed or fail together, which is only guaranteed within one database, and only the Booking module knows which booking database holds a given booking. The Payment module is the link to PayPal: it sends the money and passes PayPal's reply to Booking (rationale §3).

#### 5. Payout status

| Status | When it is set |
|---|---|
| `PENDING` | The attempt is created with the cancellation (or failed booking). PP then sends the payment to PayPal. |
| `SUCCEEDED` | PayPal confirms the payment went through (D05). |
| `FAILED` | PayPal reports a failure; its reason is stored in `failure_cause`. |

PP checks that each message genuinely comes from PayPal, and changes a status only while it is `PENDING`, so a repeated message has no effect. If PayPal has not replied after 10 minutes, PP asks it directly (D05). Every change also creates a `PAYOUT_UPDATED` notice for CP (PP-MONEY-M03).

Who cancelled is recorded on the booking (slice S4) as `cancelled_by`: `CUSTOMER` or `RECEPTIONIST` (D06).

#### 6. Rules enforced by the database

These hold even if the application code has an error (rationale §7):

- Every payout belongs to a price quote.
- Payout attempts for one quote are never numbered twice (`quote_id` and `attempt_no` are unique together).
- A provider has at most one payment account, and a PayPal account cannot be connected to two providers (`paypal_merchant_id` is unique).
- A notice exists if and only if the change it reports was saved.

#### 7. Assumptions recorded on #76

Two questions remain open (rationale §10); this report uses the proposed answers:

- **Second payout attempt:** the receptionist starts it by pressing "Try again". There is no automatic retry, so money is never sent twice by mistake.
- **A notice that fails ten times:** it is marked as failed and listed for the team. CP can still read any booking's current state from the booking list.

The changes agreed at the data model session on 27 Nov (#44) are included.

**Sources:** [PP SRS](ProviderPortalSRS_v1.0.pdf) §2.6; [entities rationale](entities-rationale.md) §§3, 4.14, 5.3–5.4, 7, 10; [architecture](entities-architecture.md) E07, E08; [decisions](decisions.md) D03–D06, D20.

### 3.8 Rules the database enforces

| Rule | How |
|---|---|
| No two accounts share an email, phone or Google identity | Unique on each |
| A provider has exactly one profile | Shared key |
| A room cannot have an unknown or repeated amenity | Two-part key, link to `amenity` |
| A room has at most one discount package | `room_discount` is keyed by room |
| A branch can only be in a seeded city | Link to `city` |
| One quote, one CP request and one payment each make at most one booking | Unique `quote_id`, `request_id`, `payment_reference` (D19) |
| One PayPal payment activates at most one PMS year | Unique `paypal_order_id` |
| A notice is saved if and only if its change is saved | Same transaction, same database (D20) |
| Two customers cannot both take the last room | Quote creation takes a per-room advisory lock in the booking database, then counts bookings and live holds (D11) |

Not enforced by the database: links between the main database and the booking databases. Those are plain IDs plus copied facts (R4).

### 3.9 Feature coverage (M1-P01)

| PP SRS feature group | Entities | Outside PostgreSQL |
|---|---|---|
| 2.1 Registration | `provider_account` (incl. activation link), `country` | Email service |
| 2.2 Login and sessions | `provider_account`, `refresh_token` | Redis: login; Google (S07) |
| 2.3 Profile | `provider_profile`, `provider_account` | File store: R2 |
| 2.4 Rooms, images, classification | `branch`, `city`, `room_listing`, `room_image`, `amenity`, `room_amenity`, `archived_room_listing`; `booking` for workflow lists | File store: R2 |
| 2.5 Search | `room_listing.search_text`, `room_amenity`, `provider_profile`, `branch`, `city`; `booking` and `price_quote` for availability | Redis: cache |
| 2.6 Reservations and money | `price_quote`, `booking`, `return_payout`, `outgoing_message` | PayPal; CP |
| 2.7 Rating statistics | none | CP; Redis: cache |
| 2.8 Discounts | `discount_package`, `room_discount`; copied into `price_quote` | |
| 2.9 PMS subscription | `pms_subscription` | PayPal |
| 2.10 Event recommendations | `provider_profile`, `branch`, `city`, `room_listing` (read only) | CP; Redis: cache; live connection |
| S04 Backup backend | `shedlock` | Render router |

---

## 4. Architecture

### 4.1 Backend modules (BE-M01)

One Spring Boot application, cut into nine modules by feature group (A04). Each module is a bounded context: it owns its tables and nobody else reads them (R2).

| Module | Owns | Public interface idea (what other modules may ask) | Calls |
|---|---|---|---|
| Auth | Accounts, activation, login, lockout, logout, refresh tokens, Google sign-in | "Who is this token?"; account basics by ID | Email service, Redis: login, Google |
| Profile | Public profile, logo upload and resize | Public profile by provider ID | Auth |
| Property | Places, branches, rooms, images, amenities, room archive | Room, branch and city facts by ID; room search; ownership checks | n/a |
| Discount | Packages, room-to-package links | "Which package applies to this room now?" | Property |
| Booking | Quotes, bookings, availability, approve and cancel, return payout records, notices, the two shards | Availability for rooms and dates; payout result updates | Property, Discount, Payment, CP |
| Payment | PayPal gateway; PMS subscription | Check a payment; send a payout; start a PMS payment | PayPal, Booking |
| Search | Nothing. Builds search answers for CP. | n/a (partner-facing only) | Property, Discount, Rating |
| Rating | Rating cache; statistics page | Rating summaries for a list of providers | CP, Redis: cache |
| Event | Live connection with CP; top-two picking | n/a (partner-facing only) | Property or Search, Rating |

Exact Java interface names and method lists are written with the code in Milestone 2; the table above gives what each interface offers.

A small **common** area holds shared plumbing: checking partner passes, the CP sender, and job locks (A04).

### 4.2 How module boundaries are enforced (BE-M02–M06, A05)

- **Package rule.** A module's top package holds only its public interface and shared data shapes. Everything else is in an `internal` sub-package (BE-M03, BE-M04).
- **Build check.** A Spring Modulith test fails the build if any module uses another module's `internal` code. The rule is enforced, not hoped for (A05).
- **Layers inside a module.** Controller calls only the service. Service calls only the repository (BE-M02).
- **Data shapes.** Each module has external DTOs (other modules may use them) and internal DTOs (private). Responses carry only the fields the caller needs (BE-M05, BE-M06). Example: profile responses never carry the password hash, because it is in another module's table (E01).

### 4.3 Partner path vs website path (A06, INT-M02/M03)

| Path | Caller | Check | Example |
|---|---|---|---|
| `/api/v1/...` | Our website (receptionist) | Login token (JWE) checked against Redis: login (PP-LOGIN-M01, M03, M04) | Approve a booking |
| `/partner/v1/...` | CP backend | Signed short-lived pass, checked with CP's public key (D21) | Create a booking |

Same application, different checks. A partner pass never works on a website path, and the reverse. Partner controllers sit in each module beside the website controllers and call the same services.

### 4.4 Sharding (BE-M07, A03, D27)

- Two separate PostgreSQL databases, one per country. Only the Booking module's data layer knows about them (A03).
- **Routing with an ID:** read the `US-` or `CA-` prefix (E09).
- **Routing without an ID** (a new quote): Booking asks Property for the room's country.
- **Lists that span countries** (a customer's bookings; a provider with branches in both countries; the notice retry job): ask both and merge.
- Rooms and accounts are not sharded. They stay in the main database.

### 4.5 Caching (BE-M08, D13, D28)

| Question | Answer |
|---|---|
| What is cached | Rating summaries per provider (`rating:{providerId}`) and the full statistics for the ratings page (`rating-stats:{providerId}`), as CP calculated them |
| Where | Redis: cache (separate from Redis: login, A07) |
| Access path | Search or Event asks the Rating module. Rating looks in Redis. For any provider not found, it sends one batch request to CP (RATING-02), stores the answers and returns them. |
| Expiry | 10 minutes, by time only |
| Invalidation | None before expiry. The SRS says ratings need no real-time update (PP SRS §2.7). |
| Not cached | Search results. We add that only if search is visibly slow (D28). |

Every Redis key, with its expiry, owner and the failure behaviour of each Redis instance (including the token blacklist in Redis: login), is listed in [entities-rationale.md §2.1](entities-rationale.md#21-redis-keys).

### 4.6 Frontend structure (FE-L01–L05, FE-M01–M03, A12–A14)

React with Vite, built as a plain website and deployed separately from the backend (A12).

| Folder | Holds | Requirement |
|---|---|---|
| `components/common` | Shared, configurable display pieces (buttons, labels) | FE-M01 |
| `features/<area>/ui` | Rendering and user interaction only | FE-L02, FE-M02 |
| `features/<area>/hooks` | Behaviour, state access and service calls | FE-L03, FE-M03 |
| `features/<area>/services` | Backend calls and request/response handling | FE-L04, FE-M03 |
| `features/<area>/styles` | The feature's CSS, in its own files | FE-M02 |
| `state/` | Shared state: login state in a small store; server data through TanStack Query | FE-L05, A14 |

Feature folders: auth, profile, property (branches and rooms), bookings, discounts, ratings, subscription (A13). They mirror the backend modules.

**Rule:** UI files never call the backend. They call a hook; the hook calls a service (FE-L01–L04).

### 4.7 Deployment (DEP-M01/M02, A17, D22, S04)

- PP and CP each run on Render and talk over the network (DEP-M01, A17). Still to confirm with Dr. Tri: whether separate Render services count as separate machines.
- Every part is its own Docker service (DEP-M02). Render gives each public service a web address with trusted HTTPS, so we run no front-door server of our own (D22). This is also what lets PayPal reach our webhook (D05).

| Render service | Count | Note |
|---|---|---|
| Backend | 1 service, 2 instances | Identical, no state in memory (R8, PP-BOOK-U01). Render's router spreads requests and skips an instance that fails its health check (S04) |
| Frontend | 1 | Docker web service serving the built website |
| PostgreSQL | 3 | Main, booking USA, booking Canada; official image with a disk |
| Redis | 2 | Login (with a disk for its save file), cache |
| Mail-catcher | 1 | Development only, on our own machines; a real sender for the demo (A10) |

- Logos and room images go to Cloudflare R2, outside Render, because the two backend instances cannot share a disk. MinIO stands in for it in development (A09). DEP-M02 does not list file stores, so this outside service is used like PayPal.
- Timed jobs (notice retries, payout safety check, clean-ups) take a `shedlock` lock so only one copy runs each job.

Render plans and web addresses are chosen when PP is first deployed in Milestone 2.

### 4.8 Required C4 diagrams (ARCH-D01–D06)

Rules for all six: C4 notation; consistent level of detail; other containers, CP and external systems drawn as plain boxes with no insides (ARCH-D04); every box has a short responsibility and its technology; every arrow names its channel, REST or Socket (ARCH-D05); boundaries match the modules and folders in this report (ARCH-D06).

#### Figure 1. Backend container diagram

![Backend container diagram](diagrams/backend-container.drawio.png)

*Backend container diagram (ARCH-D01). Drawn by S1 Accounts, Security & PMS (Luong Anh Huy). Source: `docs/diagrams/backend-container.drawio`.*

#### Figure 2. Frontend container diagram

![Frontend container diagram](diagrams/frontend-container.drawio.png)

*Frontend container diagram (ARCH-D01). Drawn by S3 Search, Ratings & Events (Nguyen Dinh Lam). Source: `docs/diagrams/frontend-container.drawio`.*

#### Figure 3. Backend component diagram: Booking

![Backend component diagram: Booking](diagrams/backend-component-booking.drawio.png)

*Backend component diagram: Booking (ARCH-D02). Drawn by S4 Booking (Huynh Quang Dong). Source: `docs/diagrams/backend-component-booking.drawio`.*

#### Figure 4. Backend component diagram: Payment

![Backend component diagram: Payment](diagrams/backend-component-payment.drawio.png)

*Backend component diagram: Payment (ARCH-D02). Drawn by S5 Payments & Cancellation (Nguyen Phan Duc Anh). Source: `docs/diagrams/backend-component-payment.drawio`.*

#### Figure 5. Frontend component diagram: Bookings

![Frontend component diagram: Bookings](diagrams/frontend-component-bookings.drawio.png)

*Frontend component diagram: Bookings (ARCH-D03). Drawn by S4 Booking (Huynh Quang Dong). Source: `docs/diagrams/frontend-component-bookings.drawio`.*

#### Figure 6. Frontend component diagram: Property

![Frontend component diagram: Property](diagrams/frontend-component-property.drawio.png)

*Frontend component diagram: Property (ARCH-D03). Drawn by S2 Rooms, Branches & Discounts (Nguyen Dinh Song An). Source: `docs/diagrams/frontend-component-property.drawio`.*

---

## 5. Feature Walk-Throughs (M1-P02)

Five traces, one per slice. Each names the frontend part, backend module, data store and partner or external call it passes through. Website routes under `/api/v1` are named only where an owner fixed them; the rest are defined with the code in Milestone 2.

### 5.1 S1: register, activate and log in

This walkthrough traces **register → activate by email → log in (password and Google sign-in)** through the auth UI, backend components, and data stores. Account and token fields are shown in the [ER Diagram](diagrams/entities-erd.drawio). Website auth operations are internal to Provider Portal and use the `/api/v1` API.

#### 1. Register & Activate by Email

1. **Submit registration form:** The receptionist enters email, phone, country of residence, company name, address, password, and repeat password; all fields are required. The request travels through **features/auth UI → hook → service → Auth controller**.
2. **Validate and save account:** The **Auth controller → Auth service → Auth repository** validates required values and rejects duplicate email or phone. The repository saves a `PENDING_ACTIVATION` account in the **main database** with the password hash, activation-token hash, and a 24-hour expiry.
3. **Send activation email:** The **Auth service → Email Service [SMTP]** sends an activation link containing the raw token to the receptionist. Only the token hash is stored in the main database.
4. **Open activation link:** The receptionist opens the link in **features/auth UI**. The callback travels through **hook → service → Auth controller → Auth service → Auth repository**.
5. **Activate account:** The repository loads the account from the **main database**. Auth hashes the submitted token, checks its hash and expiry, marks the account `ACTIVE`, and clears both activation-token fields. Resending creates a new token and invalidates the previous link.

#### 2. Log In with Password, Lockout & Token Renewal (S06)

1. **Submit login:** The user submits an email or phone number and password through **features/auth UI → hook → service → Auth controller**.
2. **Check lockout and verify credentials:** The **Auth controller → Auth service → Auth repository** loads the account from the **main database** and checks `lockout:{accountId}` in **Redis: login** first. A wrong password increments `login-fail:{accountId}` in Redis with a 60-second TTL; failures by email and phone count together. The proposed rule locks the account for 15 minutes after five failures in 60 seconds.
3. **Issue tokens (S06):** On successful authentication, Auth returns a JWE access token valid for 15 minutes and a refresh token valid for 7 days. The **Auth repository** stores only the refresh-token hash in `refresh_token` in the **main database**.
4. **Renew or revoke tokens (S06):** When the access token expires, **features/auth UI → hook → service → Auth controller → Auth service → Auth repository** validates the refresh-token hash in the main database, rotates it, and returns a new token pair. Reuse of an already-used refresh token is treated as theft and revokes all refresh-token rows for that account. On logout, Auth blacklists the access-token ID in **Redis: login** until expiry and revokes that refresh-token row in the main database. An already-issued access token can remain usable for up to 15 minutes.

#### 3. Log In with Google Sign-In (S07)

1. **Start Google sign-in:** The user starts sign-in through **features/auth UI → hook → service → Auth controller → Auth service**. Auth stores `oauth-state:{state}` in **Redis: login** with a 10-minute TTL and redirects the browser to Google.
2. **Authenticate at Google (outside system):** The browser authenticates with Google using OAuth2/OpenID Connect. Google redirects back with `code` and `state` to the Provider Portal auth flow.
3. **Complete registration details:** The **Auth controller → Auth service** verifies the OAuth state in Redis and exchanges the code for Google's verified email and permanent subject ID. A short-lived signed pass holds the incomplete sign-up while the user provides required details; no provider account is saved yet.
4. **Create or find the account:** Once details are complete, the **Auth service → Auth repository** creates an account in the **main database** with `status = ACTIVE`, `auth_provider = GOOGLE`, and no password. Existing Google accounts are found by `google_subject`, not email. If the email already belongs to a password account, sign-in is refused with “This email is registered with a password. Log in with your password.” Accounts are not automatically linked. A successful sign-in receives JWE access and 7-day refresh tokens; the refresh-token hash is saved in the main database.

#### 4. What Can Go Wrong (D26)

- **Invalid phone number:** If registration submits a 14-digit phone number that exceeds the allowed length, Auth returns `VALIDATION_FAILED` with a `details[]` entry for `phone`. The auth UI shows the user: **“Phone number is too long.”**
- **Account lockout:** After the proposed fifth failed login within 60 seconds, Auth rejects further attempts while `lockout:{accountId}` exists in Redis: login. The user sees that the account is temporarily locked and can try again after 15 minutes.

### 5.2 S2: add and delete a room listing

This walkthrough traces the 2 features below through across the following:
- [Property frontend component diagram](diagrams/frontend-component-property.drawio.png)
- Simple representation of backend `Property` and `Discount` modules containing the layers: controller → service → repository → database
- [Entity-Relationship Diagram data model](diagrams/entities-erd.drawio.png)
- [S2 data explanations](report/s2-data.md)

#### 1. Feature: Add a room listing
- Objective: Add room listing with amenities and a discount package
- Steps:
    1. User goes to the Property/Branch Detail component (PropertyDetail), which renders the Room Listing Form (RoomListingForm component). To populate selectable fields (e.g. amenities, discount packages, etc.), RoomListingForm uses useRoomListingForm hook, which calls roomListingService to retrieve: 
        - RoomListingForm → useRoomListingForm → roomListingService → Backend (`Property` & `Discount` modules)
    2. Backend gets list of selectable values from database (table `amenity`, `discount_package`) to return to frontend: 
        - `Property` & `Discount` controllers → services → repositories → database (tables `amenity`, `discount_package`)
    3. User fills the form, including uploading room photos, and clicks "Add". RoomListingForm uses useRoomListingForm hook to request a presigned URL for uploading photos: 
        - RoomListingForm → useRoomListingForm → roomListingService → Backend (`Property` module)
    4. Backend `Property` module generates Cloudflare R2 presigned URLs and corresponding image keys/paths to respond to the request: 
        - `Property` controller → service
    5. useRoomListingForm hook uploads photo files to Cloudflare R2 storage with presigned URLs: 
        - useRoomListingForm → Cloudflare R2 (REST upload via presigned URL)
    6. useRoomListingForm hook submits form input data and uploaded image keys/paths to the backend: 
        - useRoomListingForm → roomListingService → Backend (`Property` module)
    7. Backend `Property` module validates and saves new listing to `room_listing` table and relevant linked tables (`room_image`, `room_amenity`): 
        - `Property` controller → service → repository → database (tables `room_listing`, `room_image`, `room_amenity`)
    8. `Property` service then calls `Discount` module to save the assigned discount package - room listing record to `room_discount`: 
        - `Property` service → `Discount` public interface (in-process) → `Discount` service → repository → database (table `room_discount`)

**Note - Need to re-discuss with team:** Room listing photos uploads were originally thought to be from the frontend as PR [#101](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/provider-portal/pull/101#pullrequestreview-6124818517) states that frontend diagram include "Cloudflare R2 as a grey box (images loaded by link)", so this is the current design. However, [A09](entities-architecture.md) states "only the backend can upload or delete", so unsure on this how this would work. Also, image resizing is only required for provider avatar uploads (PP-PROFILE-M01), so room listing photos may not be necessary.

#### 2. Feature: Delete room listing
- Objective: Delete (Archive) room listing
- Steps:
    1. Within the Property Detail component (PropertyDetail), the property's room listings are displayed as a list of Room Listing Card components (RoomListingCard). Each card provides a Delete action. User clicks *Delete* on a RoomListingCard, which triggers the useDeleteRoomListing hook to send a deletion request for that room listing ID through roomListingService: 
        - RoomListingCard → useDeleteRoomListing → roomListingService → Backend (`Property` module)
    2. Backend `Property` module receives the request, verifies that the room listing has no upcoming pending or confirmed bookings with the `Booking` module public interface (in-process): upcoming bookings for this room. 
        - `Property` controller → `Property` service → `Booking` module public interface
        - If pending or confirmed bookings exist, the operation is cancelled and a 409 Conflict response is returned to the frontend. 
        - If not, the `Property` service archives the room listing (next step)
            
    3. In one transaction, the `Property` module inserts a new row in `archived_room_listing` (same ID, with `amenities` and `images` as JSON snapshots), and deletes the original record from tables `room_listing`, `room_image`, `room_amenity`, and from `room_discount` through `Discount` module's interface:
        - <u>Insert new archived room listing</u>: `Property` service → repository → database (table `archived_room_listing`) 
        - <u>Deletes record from relevant tables of `Property` module</u>: `Property` service → repository → database (tables `room_listing`, `room_image`, `room_amenity`)
        - <u>Deletes record from relevant tables of `Discount` module</u>: `Property` service → `Discount` public interface (in-process) → `Discount` service → repository → database (table `room_discount`)

#### 3. One thing that can go wrong

Receptionist submits an invalid input in the RoomListingForm (e.g. quantity = 0, missing name). Step 7 in feature 1 would invalidate these fields and send back error code 400 `VALIDATION_FAILED` along with invalid fields and message listed in `details[]`. RoomListingForm can show the message under the corresponding fields, nothing is saved to database.

### 5.3 S3: search with ratings, then the event top two

One trace for M1-P02: a customer searches in the Customer Portal, the results come back with ratings, then a Premium customer favourites an event and PP pushes the top two over the live connection. Tables and Redis keys are explained in [s3-data.md](report/s3-data.md).

**Box names** come from the [frontend container diagram](diagrams/frontend-container.drawio.png) (Backend, reached through Render) and, inside the Backend, from the module list in the design report §4.1 (Search, Rating, Event, Property, Profile, Booking) and the stores in the rationale §2 (Main database, Booking database: Canada, Redis: cache). Search, Rating and Event have no component diagram (A15), so inside a module the trace follows the layer rule: partner controller → service → repository (BE-M02).

**Example:** a customer looks for a hotel with Free WiFi in Toronto, Canada, from 10 to 12 March 2027.

#### A. Search with ratings (SEARCH-01, RATING-02)

1. The customer fills in CP's search page and clicks **Search**. CP's page → hook → service → CP's backend. These boxes are on CP's diagrams: our website is not involved.
2. **CP → PP, SEARCH-01** [REST, HTTPS]: `POST /partner/v1/providers/search` with CP's signed pass (D21). Body: `city` Toronto, `country` `CA`, `keyword` "wifi", `providerTypes` [`HOTEL`], `services` [`FREE_WIFI`], `checkIn` 2027-03-10, `checkOut` 2027-03-12, `cursor` null, `limit` 20.
3. **Render → Backend** [REST, HTTPS]: Render sends the request to one of the 2 backend copies (D22, S04). The common partner-pass check accepts it on the `/partner/v1` path (A06).
4. **Search module: partner controller** checks the request (dates, `limit` ≤ 50) and hands it to the **Search service**.
5. **Search service → Property** (room search) → Property repository → **Main database**. Reads `room_listing.search_text` for "wifi", `room_amenity` for `FREE_WIFI`, `branch` and `city` for Toronto; reads `provider_profile.category` = `HOTEL` through **Profile**. Values inside one filter combine with OR, different filters with AND (D10). One result row per branch (D08). Nothing is written.
6. **Search service → Booking** (availability) → Booking repository → **Booking database: Canada**, chosen by the branch's country (D27). For each room: `quantity` − `room_quantity` of overlapping `booking` rows in `PENDING` or `CONFIRMED` − `room_quantity` of overlapping `price_quote` holds with no `consumed_at` and a future `expires_at` (D11). The checkout day is free. Nothing is written.
7. **Search service → Rating**: "ratings for the providers of these results" (up to 20 results, one per branch; a provider with two matching branches is asked for once).
8. **Rating service → Redis: cache**, reads `rating:{providerId}` for each provider. **Hit:** provider-12 was cached 4 minutes ago, so its rating is used and CP is not asked.
9. **Miss:** provider-13 is not in the cache. **PP → CP, RATING-02** [REST, HTTPS]: `POST /partner/v1/rating-summaries/batch` with every missing ID in one call (at most 50), signed pass. CP returns `overallRating` and `reviewCount` for each; a provider with no reviews comes back as `null`, 0.
10. **Rating service → Redis: cache**, writes `rating:{providerId}` for each answer, `null` ones included, each kept 10 minutes (D13, BE-M08).
11. **Search service** builds up to 20 results, one per branch (D08), each with provider and branch details (name, type, city, logo, `overallRating`, `reviewCount`, starting price, amenities, `availableRoomQuantity`, room types) and a `nextCursor`. No review comments (D14).
12. **Backend → Render → CP** [REST, HTTPS]: `200` with the results. CP shows the list.
13. The customer scrolls. **CP → PP, SEARCH-01** again with `cursor` = `nextCursor` (D12). Steps 3–12 repeat for the next 20; most ratings are now hits. On the last page `nextCursor` is `null`.

#### B. Event top two over the live connection (EVENT-01, EVENT-02)

14. Already open: **CP's backend → Render → Backend** [Socket: STOMP over WebSocket] at `wss://{provider-backend-host}/partner/v1/live`. CP signs in with its pass in the STOMP `CONNECT` frame and subscribes to `/topic/event.recommendations`. PP runs this connection (D23, contract §5.13).
15. A Premium customer favourites "Toronto Winter Festival" in CP. CP checks Premium and saves the favourite in its own database.
16. **CP → PP, EVENT-01** [REST, HTTPS]: `POST /partner/v1/events/recommendation-requests` with `eventId`, `eventName`, `city` Toronto, `country` `CA` and the event dates.
17. **Render → Backend → Event module: partner controller → Event service.** PP replies `202 Accepted` with `accepted: true` and a `requestId` [REST]. Nothing is saved.
18. **Event service → Property and Profile** → **Main database**: branches in Toronto (`branch`, `city`), their `provider_profile` (`category`, `logo_path`) and the cheapest `room_listing.price_per_night` per branch.
19. **Event service → Rating → Redis: cache**: `rating:{providerId}` for each candidate. Most are hits from step 10; any miss goes to CP with RATING-02 and is cached as in steps 9–10.
20. **Event service** ranks: higher rating, then more reviews, then the provider that joined PP first. Providers with no reviews rank last. It keeps 0, 1 or 2 (D24). The top two give one branch per provider (D08): if a provider has several branches in Toronto, it sends the one with the cheapest room.
21. **PP → CP, EVENT-02** [Socket: STOMP] on topic `/topic/event.recommendations`, with the same `requestId`: each result in the same format as a search result, including name, type, logo URL, overall rating and price per night. No customer details. With two backend copies, the message goes through Redis publish/subscribe (`live:event-suggestions`) to the copy that holds CP's connection (rationale §2.1, still a proposal).
22. CP matches the `requestId` and shows an in-app notification to the customers who favourited the event.

**Last thing saved:** the Redis: cache entries in step 10. S3 writes no PostgreSQL rows ([s3-data.md](report/s3-data.md)).

#### What can go wrong

- **The customer picks a check-out date before the check-in date** (12 → 10 March). At step 4 the Search partner controller rejects the request before any database is read. PP replies `400` with `code` `VALIDATION_FAILED`, the wrong field (`checkOut`) and a `correlationId` (D26, contract §3.5). CP shows "Check-out must be after check-in" next to the date field, and no search runs.
- **Not an error: CP is down at step 9 and the cache is empty.** Search still answers, with `overallRating` `null` (rationale §10, proposal). The customer sees "No rating yet" instead of an error page.

#### Choices written on #66 (per "If unsure")

- D08 was settled at the CP meeting on 28 Nov: one result per branch.
- D24 tie-break was settled at the same meeting: after rating and review count, the provider that joined first.
- Event connection details (address, topic, sign-in, `202` reply) follow the S3 contract update (#64).
- The backend container diagram is not merged yet, so module and store names come from the design report §4.1 and the rationale §2. Rename here if the diagram uses different words.

### 5.4 S4: quote, pay, book and approve

This trace supports M1-P02; table explanations are in [s4-data.md](report/s4-data.md). Example: a Premium customer requests one New York room, 10–12 Dec 2026, two adults. Two nights at $120 less 10% gives **$216 USD**.

1. **First click — CP → PP, BOOK-00 [REST, HTTPS/JSON].** The customer continues to checkout. CP sends customer/membership, room, dates and guest quantities to `POST /partner/v1/bookings/quote`. Render routes to **one of the 2 backend instances** of the backend service; **Booking Partner Controller → Booking Internal Interface → Quote and Hold Service** handles the authorized request.

2. **Read quote inputs.** Quote and Hold Service calls **Property** to read `room_listing`, `branch` and `city` in **Main database** for price and country; **Discount** reads `room_discount`/`discount_package` in Main database. **Payment Service Interface → Payment Service → Payment Repository** reads `provider_payment_account` in Main database for the payee merchant ID. These are Java calls.

3. **Hold the rooms.** **Quote and Hold Service → Booking Repository → Booking Shard Router → Booking database: USA**, because the branch is in the USA (Canada uses **Booking database: Canada**). Under a per-room transaction lock, read overlapping `booking` rows and live `price_quote` holds for `[checkIn, checkOut)`, then save the locked price in `price_quote`, with `expires_at = now + 15 minutes`. BOOK-00 returns `201` with the `US-` quote ID, expiry, total and payee; pending bookings never automatically expire.

4. **CP → PayPal [REST, HTTPS/JSON; D02].** CP creates and captures the sandbox checkout for exactly $216 to that merchant. **PayPal Sandbox** returns the capture reference. PayPal APIs have no PP endpoint ID.

5. **CP → PP, BOOK-01 [REST, HTTPS/JSON].** CP sends `POST /partner/v1/bookings` with `quoteId`, stable `requestId`, capture/order references, contact details and payout email.

6. **Other instance answers this request (S04).** If that instance fails its health check, Render sends the request from step 5 to the other one. **Booking Partner Controller → Booking Internal Interface → Booking Service → Booking Repository → Booking Shard Router** reads the `US-` quote from `price_quote` in Booking database: USA and checks `booking` for an existing request result before expiry/consumption checks. Both copies share the stores.

7. **PP → PayPal: verify before saving [REST, HTTPS/JSON; BOOK-01 rule 1].** **Booking Service → Payment Service Interface → Payment Service → PayPal Gateway → PayPal Sandbox** verifies the capture, payee, amount and currency against the quote. This checks the existing charge; PayPal APIs have no PP endpoint ID.

8. **Create once.** Through **Booking Repository → Booking Shard Router**, Booking Service rechecks inventory under the room lock and atomically marks `price_quote.consumed_at` and inserts `booking` in Booking database: USA. Store the locked amounts, contact/name snapshots and `PENDING` status. BOOK-01 returns `201 BookingDetail`, with API status `PENDING_RECEPTIONIST` and payment status `CAPTURED`; CP shows “Awaiting provider approval”.

9. **CP retries BOOK-01 [REST, HTTPS/JSON; D19].** If the reply was lost, the same `requestId` and content returns `200` with the existing booking from `booking`, even if the quote has since expired. Unique quote/request/payment references prevent another booking, charge or payout. Changed content with that ID returns `409 DUPLICATE_REQUEST_CONFLICT`.

10. **Receptionist opens the pending list.** **Pages → BookingsPage → BookingWorkflowLists → useBookingLists → bookingService → HTTP utility → Backend** sends an authorized website request under `/api/v1` [REST, HTTPS/JSON]. **Booking Website Controller → Booking Internal Interface → Booking Service → Booking Repository → Booking Shard Router** reads `booking` in the relevant country store. Auth checks the token blacklist in **Redis: login**; **Shared state · state/** holds the returned frontend query cache. Pending entries appear newest first.

11. **Approve and save.** **BookingDetail → BookingActions → useBookingActions → bookingService → HTTP utility → Backend** sends the approval [REST, HTTPS/JSON, `/api/v1/...`]. **Booking Website Controller → Booking Internal Interface → Booking Service → Booking Repository → Booking Shard Router** checks provider ownership and, in one USA-shard transaction, changes `booking.status` to `CONFIRMED`, sets `decided_at` and inserts `outgoing_message` (`BOOKING_CONFIRMED`). The hook refreshes the cache; the UI shows Approved.

12. **Prepare the notice.** **Booking Jobs** acquires its lease in `shedlock` in Main database, then starts **Booking Notice Sender**. Through Booking Repository and Booking Shard Router, the sender reads the saved `outgoing_message` in the USA shard; scheduled notice scans cover both country stores.

13. **PP → CP, BOOK-04 [REST, HTTPS/JSON].** Booking Notice Sender posts the saved `eventId` and confirmed `BookingDetail` to `POST /partner/v1/booking-outcomes` (proposed `eventType: BOOKING_CONFIRMED`). CP acknowledges `200` after accepting it. **Final writes:** Booking Repository sets `outgoing_message.sent_at` in Booking database: USA; Booking Jobs then releases its `shedlock` lease in Main database. On failure, retain the notice and retry the same ID/payload up to ten attempts, then retain it for team follow-up; delivery is not guaranteed while CP stays unavailable (D20).

14. **Failure branch at step 3.** If no room is available, BOOK-00 returns `409 ROOM_NOT_AVAILABLE`. CP shows “Not enough rooms for these dates”. No new hold, charge or payout occurs (D26).

Sources: [rationale](entities-rationale.md) §§2–5, 7; [decisions](decisions.md) D02–D04, D11, D19–D20, D26–D27; [stretch goals](stretch-goals.md) S04; CommonRequirements M1-P02.

### 5.5 S5: cancel and return the money

This trace follows one paid booking from the cancel click to the last saved row: the booking is cancelled, the money is returned through PayPal, PayPal reports the result, and the Customer Portal (CP) is told (M1-P02). Box names come from the [Payment component diagram](diagrams/backend-component-payment.drawio.png) and the [system context diagram](diagrams/system-context.drawio.png). Booking's inner parts come from the [Booking component diagram](diagrams/backend-component-booking.drawio.png) (#96). Tables are explained in [s5-data.md](report/s5-data.md).

**Example:** booking `US-…-900` in New York, check-in 10 Dec 2026, paid $216.00. Today is 5 Dec.

#### A. The customer cancels through CP

1. The customer clicks **Cancel** in CP. **CP → PP, BOOK-03** [REST, HTTPS, JSON, signed pass]: `POST /partner/v1/bookings/US-…-900/cancellation-requests` with `customerId`, `requestId` and an optional reason.
2. **Render** passes the request to one of the two backend instances. **Booking Partner Controller** checks CP's pass (A06) and that the customer owns the booking, then calls the **Cancellation and Payout Service**.
3. The **Booking Shard Router** reads the `US-` prefix of the booking ID and opens **Booking database: USA** (D27). The **Booking Repository** loads the `booking` row.
4. **Rule check (D06):** a customer may cancel only before the check-in date, in the property's local calendar. Booking asks **Property** for the property's time zone. 5 Dec is before 10 Dec, so it continues.
5. **One transaction** in Booking database: USA saves three things together, or nothing:
   - `booking`: `status` = `CANCELLED`, `cancelled_by` = `CUSTOMER`, `cancel_reason`, `decided_at`. The rooms are free again at once, because cancelled bookings no longer count.
   - `return_payout`: attempt 1, `PENDING`, the full $216.00 (D06), with the quote, booking, original `payment_reference` and `payout_email` copied in.
   - `outgoing_message`: type `BOOKING_CANCELLED`.
6. PP replies **200** with the booking (`BookingDetail`), showing `cancelledBy: CUSTOMER` and `returnPayoutStatus: PENDING`. CP shows "Cancelled, refund pending".

#### B. The receptionist cancels instead

7. The receptionist clicks **Cancel** (or **Decline** on a pending booking) in `features/bookings`: **UI → hook → service → `/api/v1`** with the access token. **Booking Website Controller** calls the same cancellation service.
8. Only two things differ: the rule allows any time **before check-in**, and `cancelled_by` = `RECEPTIONIST`. Declining a pending booking is the same cancellation (D06). From here the trace continues at step 5.

#### C. The money goes back

9. After the transaction is saved, Booking calls the **Payment Service Interface** ("send a payout"). **Payment Service → PayPal Gateway → PayPal Sandbox**, Payouts [REST, HTTPS, JSON]: $216.00 to the customer's `payout_email`, with the payout's own ID (`US-return-777`) as our reference. This is a **new payment** from the provider's side, not a refund of the original (PP-MONEY-M02). PayPal's `paypal_batch_id` is saved on the `return_payout` row.
10. The **Booking Notice Sender**, started by **Booking Jobs**, sends the saved notice: **PP → CP, BOOK-04** [REST, HTTPS, JSON, signed pass], `POST /partner/v1/booking-outcomes`, type `BOOKING_CANCELLED`. CP answers **200**, and `outgoing_message.sent_at` is set. Only one backend instance runs the job at a time (`shedlock`).

#### D. PayPal reports the result

11. **PayPal Sandbox → PP** [REST, HTTPS, JSON]: `POST /api/v1/webhooks/paypal`. **PayPal Notice Controller → Payment Service**, which checks that the message really comes from PayPal (D05).
12. **Payment Service → Booking Public Interface** ("verified payout result"). The `US-` prefix on `US-return-777` names **Booking database: USA**, so no search across databases is needed.
13. **One transaction:** `return_payout.status` becomes `SUCCEEDED` (or `FAILED` with PayPal's `failure_cause`), only if it is still `PENDING`, together with a new `outgoing_message` of type `PAYOUT_UPDATED`. A repeated PayPal message changes nothing.
14. The **Booking Notice Sender** sends **BOOK-04** `PAYOUT_UPDATED` to CP. CP shows "Refund sent". **Last saved row:** `outgoing_message.sent_at` for this notice.

**Safety net (D05):** if PayPal stays silent, **Booking Jobs** finds any payout still `PENDING` after 10 minutes and asks the **Payment Service Interface** to check it with PayPal through the **PayPal Gateway**, then continues from step 12.

#### E. When CP is down (D20)

15. At step 10 or 14 CP does not answer. The notice stays in `outgoing_message`; the Booking Notice Sender adds 1 to `attempts`, stores `last_error`, and sets `next_attempt_at` to try again after 10 s, 30 s, 1 min and so on, up to 10 tries. The same notice `id` is sent each time, so CP ignores repeats. After 10 failures the notice is marked failed for the team, and CP can still read the booking with BOOK-02 or BOOK-05.

#### F. What can go wrong

- **Too late to cancel.** The customer tries on 10 Dec, the check-in day. At step 4 the rule fails and PP replies **`422 BOOKING_NOT_CANCELLABLE`** (D26). Nothing is saved and no money moves. CP shows "This booking can no longer be cancelled".
- **The payout fails.** PayPal rejects the payout email. At step 13 the payout becomes `FAILED` with PayPal's reason, and CP shows "Refund failed" with that reason. The receptionist can press **Try again**, which creates attempt 2 (proposal, rationale §10).

## 6. Quality Attributes (M1-P03)

Two advantages and two limitations for each quality, each with an example from this system.

### 6.1 Maintainability

*Written by the S2 owner.*

#### Advantages


**1. Normalized database tables in main database** 

- Relevant references:
    - Architecture: ER diagram
    - Data model: s2-data
    - Rationale: R4, 3

Since non-key data is not duplicated across tables, it is simple to correct wrong values. As a result, corrections only need to be made for one table rather than several because they only retain references. For example, when a branch address error is discovered, it can be corrected in the `branch` table, but since related tables in the main database like `room_listing` simply retain the branch reference ID, they can be unaltered. However, this does not apply to tables outside of the main database like `booking` that stores values such as `branch_address`, `branch_name` and `room_name` as a snapshot instead of just a reference ID by design.

**2. Frontend separation of concerns.**

- Relevant references:
    - Architecture: Frontend component diagram 
    - CommonRequirements: FE-L01, FE-L02, FE-L03, FE-L04, FE-L05

Each module in a modularized components design is divided into layers with distinct functions, including components for view displaying, hooks for interaction event definitions and state management, and services for backend communication. Focusing on the layer responsible for the mistake makes troubleshooting easier. For example, when a PropertyCard is clicked, the property details are not displayed, indicating a possible fault in usePropertyDetail (hooks/).

#### Limitations
**1. Archived table inconsistent values.** 

- Relevant references:
    - ProviderPortalSRS: PP-ROOM-S04
    - Rationale: 4.11
    - Decisions: D09

In the `archived_room_listing` table, certain fields that are stored in separate tables due to many-to-many relationships (e.g., `room_amenity` and `amenity`) are converted into JSON lists when archived to preserve record integrity. As a result, future modifications to these fields may not be reflected in archived records. For example, when an amenity entry is removed in `amenity` table, the `archived_room_listing` table still keeps its code, potentially causing confusion for future reviewers.
    - Despite the potential inconsistency, this also serves the purpose of an archive by preserving historical values as they were originally recorded. To avoid confusion, any changes to the `amenity` table should be properly documented.

**2. Shared components dependency**

- Relevant references:
    - Architecture: components/common
    - CommonRequirements: FE-M01

Since multiple pages may use the same shared components, modifying one component may affect other pages that depend on it. This requires additional checking and testing to ensure that existing pages work and display correctly. For example, changing the size of a shared card component may cause cards to overlap on listing pages such as property list view.
    - This is an accepted trade-off for its reusability, reducing duplicated code, and consistent component update across all dependent pages.

Sources: [rationale](entities-rationale.md); [ER diagram](diagrams/entities-erd.drawio.png), [decisions](decisions.md); [S2 data model](report/s2-data.md).

### 6.2 Extensibility

*Written by the S2 owner.*

#### Advantages

**1. Same backend module internal structure**

- Relevant references:
    - Architecture: A04, A05
    - CommonRequirements: BE-M01

Modular monolith architecture splits the backend structure into multiple modules for each system feature group, the internal structure remains similar, with layers including controller, service, repository, model, and DTOs. When a new feature group is introduced, it is established as a new module with its own internal package following the *same* structure, and the Modulith test (A05) fails the build if another module reaches its internal package (non-public).

**2. Normalized data model - main database**

- Relevant references:
    - Decisions: D09
    - Data model: ER diagram
    - Rationale: 4.10

The main database's data model is normalized, indicating that any of its non-key attribute is represented only once in a single table, which will also hold true for any future values. For example, when adding a new amenity (e.g. `DISH_WASHER`), it only requires adding a new entry in the `amenity` table and a new amenity code in the API contract. 

#### Limitations

**1. Percentage only discount**

- Relevant references:
    - Decisions: D07
    - ProviderPortalSRS: 2.8
    - Data model: s2-data
    - API contract: BOOK-00
    
For this project, the team has determined that discount packages will only be based on percentages (e.g., 10% off). As a result, specific dollar amount discounts (e.g., $20 off) are not feasible at this time. To accommodate such discounts, it would be necessary to add a new column to the `discount_package`, change values in `price_quote` table (`discount_percent`, `discount_amount`), update API contract for quoting, create two calculation paths, and conduct additional testing. 
- This trade-off is acceptable since it is easier to implement, and SRS lets the team choose the discount rule, so there is no need to complicate this feature.

**2. Database sharding by country**

- Relevant references:
    - Decisions: D27
    - ProviderPortalSRS: 2.6
    - Data model: s4-data
    - Architecture: E09
    - Rationale: 2

For database sharding, the team has decided on sharding by branch country which enables each shard to handle bookings for branches located in the US or Canada. However, this approach complicates the process of adding more countries. For instance, when expanding to Mexico, the system would need a new booking database, a new ID prefix (e.g., MX) for entries in the new shard, and lists that span countries (a customer's bookings, providers with branches in several countries) must ask three databases and merge. 
- This trade-off is acceptable for this project since the requirement is limited to just two countries.

Sources: [rationale](entities-rationale.md); [architecture](entities-architecture.md); [decisions](decisions.md); [S2 data model](report/s2-data.md); [S4 data model](report/s4-data.md).

### 6.3 Resilience

*Written by the S5 owner.*

Resilience is how well the Provider Portal (PP) keeps working, and keeps its records correct, when one of its parts or a partner system fails (M1-P03). This section gives two advantages and two limitations, each tied to a named part of the design.

#### Advantages

**1. A message to the Customer Portal is never silently lost. Data model: `outgoing_message` in the booking databases (D20, R3).**
*When* a receptionist approves a booking while the Customer Portal (CP) is restarting, *our system* still confirms the booking. The notice for CP is saved in the same database, in the same step as the booking change, so either both are saved or neither is. PP then tries to deliver it after 10 seconds, 30 seconds, 1 minute and so on, up to ten times. If CP is still down after the tenth try, the notice is kept in the table, marked as not delivered, for the team to follow up; saving is guaranteed, delivery is not. When CP comes back within those tries, it receives the notice with the same ID it would have had the first time, so a repeated delivery is ignored rather than processed twice. The same holds for refund results.
Why this design gives it: the notice and the change it reports cannot drift apart, because they are written together (R3). Sending first and saving afterwards was rejected, because any failure in between would lose the notice.

**2. One backend copy can fail without stopping bookings. Architecture: two backend instances on Render (S04, R8).**
*When* one backend instance crashes in the middle of the day, *our system* keeps serving the receptionist and CP. Render sends the next requests to the other instance, which runs the same code against the same databases. The receptionist stays signed in, because sign-in data lives in Redis and PostgreSQL, not in the instance's memory (R8). Timed jobs, such as resending notices and checking refunds, keep running, because a shared lock (`shedlock`) lets whichever instance is alive take them over.
Why this design gives it: the backend keeps nothing in memory between requests, so the two instances are interchangeable.

#### Limitations

**1. There is only one main database. Data model: the main database holds accounts, rooms and payment accounts (rationale §2).**
*When* the main database stops, *our system* can no longer sign anyone in, show rooms, run a search or make a price quote. Bookings that already exist are safe in the two booking databases, but almost no new work can start.
**Trade-off:** we accept it because the main database is small, read-mostly and shared by every module, and a second live copy would add setup and cost that the course scale does not need. **To reduce it later:** take a nightly backup of the main database, and if needed add a standby copy. A read-only copy alone would keep search and room pages working, but not sign-in, because refreshing a session writes to `refresh_token`; for that, the standby must be promoted to a writable main database.

**2. Ratings depend on CP being up. Architecture: the Rating module keeps CP's ratings in Redis: cache for only 10 minutes (D13, D28).**
*When* CP is down for more than 10 minutes, *our system* still returns search results and event suggestions, but every provider whose cached rating has expired is shown with "Rating unavailable" (not "No reviews yet", which means CP has no reviews). Returning results without ratings is a proposal (rationale §10). How to rank the event top two when no ratings or review counts are available is not agreed yet; D24's tie-break rules assume we have them.
**Trade-off:** we accept it because CP owns the reviews and PP must not keep its own copy of the scores (PP-RATING-S01), and the SRS does not require live ratings. **To reduce it later (proposal):** when CP does not answer, show the last rating we received, marked as possibly out of date, instead of dropping it.

**Sources:** [entities rationale](entities-rationale.md) §§1–2, 5.4, 4.16; [decisions](decisions.md) D13, D20, D22, D28; [stretch goals](stretch-goals.md) S04.

### 6.4 Scalability

*Written by the S4 owner.*

Scalability means handling growing demand by adding resources. These are expected benefits and limits of our proposed design, not measured capacity claims (M1-P03).

#### Two advantages

**1. Booking data is split by branch country (D27, A03, BE-M07).** Each country database owns its `price_quote`, `booking`, `return_payout` and `outgoing_message` rows. When USA and Canada receptionists request their country-specific booking lists at the same time, Booking Repository queries the respective databases, so those reads can run in parallel over separate datasets. The `US-`/`CA-` ID prefix routes a booking lookup directly to its country store (E09). This distributes booking storage and query work instead of making both countries share one booking database.

**2. Stateless backend copies can share request load (R8, S04).** When more customers request quotes, Render's router can distribute requests across the two backend instances. Both use the same PostgreSQL stores and Redis login data, so a request does not depend on login state held by one instance. Adding instances can increase application processing capacity while the shared stores have spare capacity. Because PP is a modular monolith, this expands the whole backend, including its Booking module.

#### Two limitations

**1. Country shards can grow unevenly (D27, A03).** When USA bookings grow much faster than Canadian bookings, the USA database handles most writes; spare Canada capacity cannot process those USA rows under the current routing rule. We accept two stable country keys because routing is simple. Initially we could give the busy database more resources. Later, splitting that country further would require data migration and changes to Booking Shard Router and the ID-routing scheme.

**2. Main database remains a shared capacity limit (A03, rationale §2).** When room searches and quote requests grow together, Property still reads `room_listing` and `branch` from the same Main database, even with more backend copies. Its CPU, I/O or connection capacity can therefore limit growth. One store keeps shared property data simpler to manage at this scale. We would first tune queries and indexes; later, a read replica could serve reads that tolerate delayed updates, while writes and freshness-sensitive checks stay on the primary.

Sources: [decisions](decisions.md) D27; [entity architecture](entities-architecture.md) E09/A03; [rationale](entities-rationale.md) §§1–2; [stretch goals](stretch-goals.md) S04. Render routing follows the [#92 hosting update](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/provider-portal/pull/92), currently a draft dependency.

### 6.5 Security

*Written by the S1 owner.*

#### Advantages

1. **Dedicated login Redis for revocation and account lockout (`Redis: Login`, `Auth` module, PP-LOGIN-M02 / PP-LOGIN-M04)**  
   Separating `Redis: Login` from `Redis: Cache` means flushing cached ratings cannot log users out or clear active lockouts. `Auth` checks the access-token blacklist on every logged-in request. Five failed login attempts for the same account within 60 seconds trigger a lockout; email and phone attempts for that account add up. The proposed lockout duration is 15 minutes, not a confirmed requirement. If login Redis is unavailable, logins and logged-in requests fail closed with `503` because the blacklist cannot be checked.
   *Concrete example:* When a receptionist logs out, `Auth` adds the access-token ID to the blacklist in `Redis: Login` until that token would otherwise expire (at most 15 minutes from issuance, not necessarily 15 minutes after logout) and revokes its row in `refresh_token` (`Main Database`). If the token is replayed before its expiry, `Auth` finds its ID on the blacklist and rejects the request.

2. **Separate partner and website routes with distinct authentication checks (Shared Infrastructure, A06, D21)**  
   The same backend uses `/api/v1/**` for the provider website and `/partner/v1/**` for `Customer Portal`, with separate checks so credentials for one caller cannot be used on the other's routes. Partner passes are signed, last about a minute, and carry sender, recipient, permissions, and expiry claims.
   *Concrete example:* When `Customer Portal` requests a price quote via `POST /partner/v1/bookings/quote`, Shared Infrastructure verifies the partner pass before `Booking` processes it. If a receptionist's access-token JWE is sent to that partner route, the partner check rejects it.

#### Limitations

1. **Membership-tier trust (D25)**
   BOOK-00 accepts `membershipTier` from the authenticated `Customer Portal`; `Provider Portal` no longer calls MEMBER-01. The signed partner pass authenticates CP, but does not independently verify the customer's tier.
   *Concrete example:* If CP sends an incorrect membership tier with a quote request because of a bug or compromised partner credentials, PP could apply an unentitled discount.
   *Trade-off:* PP avoids a membership lookup on every quote and does not own customer accounts or a membership database. It still stores booking contact details such as customer email and phone, and payout details such as the payout email.

2. **Public endpoint on Render (D22, A17)**
   The Render deployment exposes the provider portal over HTTPS so CP can call PP and PayPal can deliver webhooks. This also makes the public endpoint reachable by internet traffic.
   *Concrete example:* A bot repeatedly submits wrong passwords for one account to `POST /api/v1/auth/login`. The documented account lockout after five failures for that account within 60 seconds is an existing control; the documentation does not establish IP-based rate limiting.
   *Trade-off:* Existing documented controls include HTTPS, signed short-lived partner passes for CP routes, and PayPal signature verification for webhook notices. IP allowlisting for `/partner/v1/**` and PayPal webhooks, and rate limiting at the edge or application, are proposed mitigations—not existing controls.

### 6.6 Performance

*Written by the S3 owner.*

How fast the system answers the requests that happen most: CP's searches and the event top two (M1-P03). Two advantages and two limitations, each tied to a named part of the design.

#### Advantages

**1. Ratings are fetched in bulk and kept 10 minutes. Architecture: Rating module, Redis: cache, RATING-02 (D13, D28, BE-M08).**
*When* a customer opens a search page of 20 results, one per branch (D08), *our system* reads `rating:{providerId}` from Redis: cache for the providers of those results and makes **one** RATING-02 call to CP for the ones that are missing, instead of up to 20 calls. When a second customer searches the same city within 10 minutes, CP is not called at all. The event top two (EVENT-02) reuses the same cache.
Why this design makes it fast: CP owns the ratings and we must not store or recalculate them (R5, PP-RATING-S01), so a short-lived copy in Redis is the only way to avoid asking CP every time (R6).

**2. Multi-field search hits one indexed column, and results come 20 at a time. Data model: `room_listing.search_text` (PP-SEARCH-M01, D10, D12).**
*When* a customer types "Single Bed Free WiFi Homestay", *our system* matches the typed words against one indexed `search_text` column that already holds the room name, bed type, amenity names, provider name, category and city, instead of searching the text of several tables. The filters (amenity, category, city) are then applied through `room_amenity`, `provider_profile`, `branch` and `city`, as in the walk-through (step 5). It returns the first 20 results with a next-page token, and CP asks for the next 20 only when the customer scrolls.
Why this design makes it fast: one index lookup per search, and no page ever carries more than 50 rows.

#### Limitations

**1. Ratings can be up to 10 minutes old. Architecture: Rating module, Redis: cache (D13, D28).**
*When* a customer posts a review in CP, *our system* keeps showing the old rating in search results and may pick a different event top two until the cached `rating:{providerId}` expires, because CP does not tell us when a rating changes.
**Trade-off:** we accept it because the SRS says rating displays need no real-time updates (§2.7), and it saves up to 20 calls per search page. **To reduce it later:** shorten the life of each entry, or let CP send a "rating changed" notice so we delete that one key.

**2. Free rooms are counted on every search, in a second database, with no join. Data model: `room_listing` in the Main database, `booking` + `price_quote` in a booking database (D11, D27, D28).**
*When* a customer searches Toronto for 10–12 March, *our system* first reads the matching rooms from the Main database, then asks Booking to count overlapping bookings and live holds in Booking database: Canada. That is two steps with no join between them, and search results are not cached. Because Search owns no tables (R2), it also goes through the Property, Booking and Rating interfaces instead of one query.
**Trade-off:** we accept it because the count is always correct. A stored "rooms free per night" table was rejected: it would be a second copy of the bookings that cannot be saved in the same transaction (R3, rationale §4.8). **To reduce it later:** cache search results for one minute and drop them when a room or booking in that city changes (the option kept in reserve in D28).

Sources: [rationale](entities-rationale.md) §1, §2.1, §3, §4.8; [decisions](decisions.md) D10–D13, D27, D28; [S3 data model](report/s3-data.md).

## 7. Partner Integration Summary

All REST paths are relative to `/partner/v1`, over HTTPS (D22), with a signed pass on every call (D21). Paths come from the contract (`api-contract`, v0.3, with the v0.4 updates in review). The "after our decisions" column follows [api-contract-conflicts.md](api-contract-conflicts.md).

| ID | Endpoint | Provides | Calls | Channel | After our decisions | CP proposal differs? |
|---|---|---|---|---|---|---|
| SEARCH-01 | `POST /providers/search` | PP | CP | REST | Keep. Codes not display text (D09). 20 per page (D12). | **Yes.** CP added review comments; we drop them (D14), and both teams asked the lecturer. One result per branch, agreed with CP on 28 Nov (D08). |
| SEARCH-02 | `GET /providers/{providerId}/rooms` | PP | CP | REST | Rooms of the branch picked in SEARCH-01 (D08); the v0.4 path is in review | Agreed: branch rooms after selection (28 Nov) |
| SEARCH-03 | `GET /rooms/{roomId}` | PP | CP | REST | Keep. CP's added fields accepted. | No |
| BOOK-00 | `POST /bookings/quote` | PP | CP | REST | Keep. Add `membershipTier`. Write the "room gone after payment" rule (D04). | **Yes.** Contract says PP verifies membership through MEMBER-01 and uses DISCOUNT-01. |
| BOOK-01 | `POST /bookings` | PP | CP | REST | Keep. Add repeat rules (D19). Quote values win. | Gap only |
| BOOK-02 | `GET /bookings/{bookingId}` | PP | CP | REST | Keep, using the one shared `BookingDetail` (D18) | **Yes.** Contract has four booking shapes. |
| BOOK-03 | `POST /bookings/{bookingId}/cancellation-requests` | PP | CP | REST | Keep. Add receptionist rule, full amount, `cancelledBy` (D06). | Gap only |
| BOOK-04 | `POST /booking-outcomes` | CP | PP | REST | Keep. Add save-then-retry rule (D20). | Gap only |
| BOOK-05 | `GET /customers/{customerId}/bookings` | PP | CP | REST | Keep. Used for "my bookings" and review eligibility (D15, D17). | **Yes.** Contract says CP keeps a local copy; we say PP holds the only copy. |
| REVIEW-01 | `POST /reviews/eligibility-check` | PP | CP | REST | **Remove** (D15) | **Yes.** Still in contract. |
| RATING-01 | `GET /providers/{providerId}/ratings` | CP | PP | REST | Keep for the statistics page | D16 agreed on 28 Nov: CP calculates each percentage out of the reviews in that option's star group |
| RATING-02 | `POST /rating-summaries/batch` | CP | PP | REST | Keep. We cache 10 min (D13). | **Yes.** CP added comments here too (D14). |
| DISCOUNT-01 | `GET /rooms/{roomId}/discount-policy` | PP | CP | REST | **Remove**, or keep for display only (D03, D07) | **Yes.** Still in contract. |
| MEMBER-01 | `GET /customers/{customerId}/membership` | CP | PP | REST | **Remove** (D25) | **Yes.** Still in contract. |
| EVENT-01 | `POST /events/recommendation-requests` | PP | CP | REST | Keep. Cut `searchUrl`. | No |
| EVENT-02 | topic `event.recommendations` | PP | CP | Socket (STOMP over WebSocket; PP hosts) | Keep. Add technology, address, sign-in, reconnect (D23). | Agreed on 28 Nov: highest rating, then more reviews, then the provider that joined first (D24). |

**Other differences that touch every endpoint:**

- Examples use Vietnam and VND. Ours are USA/Canada and USD (D01).
- Fixed values are display strings in the contract. Ours are codes (D09).
- Error names and paging limits are "to be agreed" in the contract. Ours are fixed (D26, D12).
- Dates: check-in and check-out are the property's local dates (D29).

**Calls that are not part of the partner contract:** PayPal Orders check, PayPal Payouts, PayPal webhook into PP (D05), Google sign-in (S07), activation email (A10).

**Contract version:** these changes go into v0.4. On 2 Dec 2026 the S1, S3, S4 and S5 updates were merged into the `api-contract` repository and the S2 update was still in review, so CP had not yet accepted v0.4.

---

## 8. Stretch Goals Included

| ID | What | What it changes in the design |
|---|---|---|
| S02 | Teamwork at Ultimo (TW-U01–U06) | No design change. Every task has a Definition of Done checklist. |
| S03 | JSON example for every endpoint (TW-U04) | No design change. Examples go in the contract and feed the fake CP used in development (A19). |
| S04 | Backup booking backend (PP-BOOK-U01) | Two backend instances behind Render's router. Rule R8: nothing kept in memory. New `shedlock` table so timed jobs run once. Images in Cloudflare R2. |
| S06 | Refresh tokens (PP-LOGIN-U02) | New `refresh_token` table. Short access token, 7-day refresh token, each refresh token used once. |
| S07 | Google sign-in (PP-REG-U01/U02, PP-LOGIN-U01) | `provider_account` gains `auth_provider` and `google_subject`; `password_hash` becomes optional. A "complete your details" step before the account row is created. Google becomes an external system on the diagrams. |
| S08 | PayPal webhook | Already core (D05). Needs the public deployment (D22) and a signature check. |
| S09 | Live receptionist updates | No new table. A second use of the live connection. Each provider must receive only its own bookings. Adds a live path to the frontend Bookings component. |

**Not taken:** S05 headless UI. So the frontend component diagrams stay at the Medium form: two related business components (ARCH-D03, A16).

The lecturer has not yet said whether single Ultimo items earn marks (S01, as of 2 Dec 2026).

---

## 9. Open Items

| # | Item | What it blocks | Owner / due |
|---|---|---|---|
| 1 | **D08 Branches in search:** settled with CP on 28 Nov, one result per branch | SEARCH-01, SEARCH-02, EVENT-02. No table change. | Closed |
| 2 | **D16 Rating statistics:** settled with CP on 28 Nov, percentage out of the reviews in that option's star group, calculated by CP | RATING-01 shape; the statistics page. Nothing in PostgreSQL. | Closed |
| 3 | **D14 risk:** CP's reading of PP-SEARCH-S02 ("comments" in search) matches the SRS literally. Both teams asked the lecturer on 28 Nov. | SEARCH-01, RATING-02. If PP must return them, comments ride in the rating cache; still no table. | Lecturer |
| 4 | **Lockout length** (PP-LOGIN-M02 asks us to document it). Proposal: 15 minutes, in Redis. Recovery policy also needed. | Section 5.1 | Team |
| 5 | **D24 last tie-break:** settled with CP on 28 Nov, the provider that joined first | EVENT-02 | Closed |
| 6 | **Provider's PayPal payee account**: resolved. Connected through Log in with PayPal and stored as `provider_payment_account` (entities-rationale.md §4.14). Tested on staging only, with sandbox credentials. Known limit: return payouts are sent from one platform sandbox account acting for the provider. | Section 5.4; PP-MONEY-M01 | S5 to confirm the sign-in scope |
| 7 | **Live messages with two backend copies** (S04 with D23 and S09) | Section 5.3; Section 5.4 | Team |
| 8 | **Who supplies availability to Search** (Booking's interface is not in Search's listed calls) | Section 5.3; module table in 4.1 | Team |
| 9 | **Receptionist "reject":** D11 mentions rejected bookings, but the status list is only `PENDING`, `CONFIRMED`, `CANCELLED`. We assume reject = cancel by receptionist, with a payout. | Section 5.5 | Team |
| 10 | **One live hold per customer per room** (D04) is not in the list of enforced rules | Section 3.8 | Team |
| 11 | **Payout retry:** who starts attempt 2; payout call timing relative to the commit | Section 5.5 | Team |
| 12 | **Redis: login restart:** effect on revoked tokens and lockouts | Section 6.5 | Team |
| 13 | **Smaller assumptions:** when `provider_profile` is created; where the browser keeps tokens; `search_text` refresh timing; search behaviour when CP is down and the cache is empty; time zone lookup on cancel; ownership check in Discount; what happens to a notice after 10 failed tries | Section 5 | Team |
| 14 | **PMS scope:** does PP-PMS-S01's evidence need a partner squad at Medium? | `pms_subscription` only records the entitlement today | Lecturer (D31) |
| 15 | **Outside checks:** USA + Canada is inside our sub-region (D01); Payouts is enabled on the sandbox business account (D02); CP agrees to use a STOMP client (A11) | D01, D02, D23 | Team / CP |
| 16 | **Six C4 diagrams:** drawn, shown in section 4.8 with their owners | Section 4.8; M1-D01 | Closed |

---

## 10. Appendix: Requirement → Section Map

| Requirement | What it asks | Answered in |
|---|---|---|
| M1-D01 | Design report, complete data model, C4 diagrams; explain entities, relationships, coverage | This report; section 3; section 4.8; [entities-rationale.md](entities-rationale.md) |
| M1-D02 | Project Charter, API contract, task records, stand-up minutes, sprint review, contribution declaration | Outside this report: [project board](https://github.com/orgs/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/projects/1); [API contract](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/api-contract) (v0.4); stand-up minutes in issues #42 (week 4) and #82 (week 5); sprint review and contribution declaration (#48). The Project Charter is submitted with the milestone files. |
| M1-P01 | Data model supports the required features | Section 3.9 |
| M1-P02 | Trace feature workflows through layers, modules, data stores, partner and external systems | Section 5 (five traces); section 4.8 container diagrams |
| M1-P03 | Two advantages and two limitations for six qualities | Section 6 |
| M1-P04 | Clear, consistent presentation materials | Glossary in section 1; presented straight from this report and the diagrams |
| ARCH-D01 | One backend and one frontend container diagram | Section 4.8, figures 1–2 |
| ARCH-D02 | Two backend component diagrams with partner and external paths | Section 4.8, figures 3–4 (Booking, Payment; A15) |
| ARCH-D03 | Two frontend component diagrams | Section 4.8, figures 5–6 (Bookings, Property; A16) |
| ARCH-D04 | Consistent abstraction levels | Section 4.8, shared rules |
| ARCH-D05 | Responsibilities, technology, channels | Section 4.8, shared rules; channels in sections 2 and 7 |
| ARCH-D06 | Diagrams match the chosen architecture and boundaries | Section 4.8, shared rules; sections 4.1, 4.6 |
| BE-M01 | Modular monolith, bounded contexts | Section 4.1 |
| BE-M02 | Layer access rule | Section 4.2 |
| BE-M03, BE-M04 | External and internal service APIs through interfaces | Sections 4.1, 4.2 |
| BE-M05, BE-M06 | DTOs; internal and external kept apart | Section 4.2 |
| BE-M07 | Shard the Primary Resource | Sections 3.2, 3.6, 4.4 |
| BE-M08 | Redis caching with stated expiry | Section 4.5 |
| FE-L01–L05 | UI, hook, service and state layers | Section 4.6 |
| FE-M01–M03 | Common components; packaged feature components | Section 4.6 |
| DEP-M01, DEP-M02 | Multiple machines; everything in Docker | Section 4.7 |
| INT-M01 | Consume the real partner's data over REST | Sections 4.5, 7 (RATING-01/02) |
| INT-M02 | Provide the partner what it needs | Section 7 |
| INT-M03 | Only the trusted partner may call | Sections 4.3, 6.5 |

**Source documents:** [entities-rationale.md](entities-rationale.md) · [decisions.md](decisions.md) (D01–D31) · [entities-architecture.md](entities-architecture.md) (E01–E11, A01–A19) · [stretch-goals.md](stretch-goals.md) (S01–S10) · [api-contract-conflicts.md](api-contract-conflicts.md) · [executive-summary.md](executive-summary.md) · `CommonRequirements_v1.0`, `ProviderPortalSRS_v1.0`.
