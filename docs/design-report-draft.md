# RoomScanner Provider Portal: Milestone 1 Design Report (DRAFT)

> **Draft status.** Written from the team docs on 26 Nov 2026. Unfinished work is marked `[PLACEHOLDER…]`. Steps we had to assume are marked `[CHECK]`. Find them with `grep -n "\[PLACEHOLDER\|\[CHECK\]" docs/design-report-draft.md`.

## 1. Cover

| | |
|---|---|
| **Subsystem** | Provider Portal (PP) of RoomScanner |
| **Squad** | Squad Unicorn · GitHub organisation `ISYS3461-ROOMSCANNER-SQUAD-UNICORN` |
| **Team** | Provider Portal team. Partner team: Customer Portal (CP) |
| **Members** | `[PLACEHOLDER: member names + GitHub usernames]` |
| **Date** | 26 Nov 2026 (draft). Milestone 1 is due 4 Dec 2026. |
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
| Email service | n/a | Send activation emails | SMTP `[CHECK]` (protocol not stated in docs) | PP-REG-S03, A10 |
| Google | n/a | Sign-in identity | OAuth sign-in through Spring Security | S07, PP-REG-U01 |

**What PP does not own:** customers, membership, reviews, ratings, events and favourites. CP owns them. PP stores CP's customer ID only (R5, PP-RATING-S01, PP-EVENT-S01).

![System context](diagrams/system-context.drawio.png)


---

## 3. Data Model

**Source of truth:** [entities-rationale.md](entities-rationale.md). It gives every field, its reason and the rejected alternatives. This section is a summary. If the two differ, entities-rationale.md wins.

![ER diagram](diagrams/entities-erd.drawio.png)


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

### 3.3 Entities by owning module

One short paragraph each: purpose, then the one choice worth defending. Field tables are in entities-rationale.md §4–5.

**Auth module (main database)**

- **`provider_account`**: the login identity, one per provider (PP-REG-S01). *Choice:* login data is kept apart from the public profile, so the password hash is never loaded to show a profile (E01, BE-M05). No role column, because there is one role.
- **Activation link** (two fields on `provider_account`): the email activation link (PP-REG-S03). *Choice:* not its own table. An account has one live link at a time and nothing needs a history, so a resend overwrites the link and activating clears it. We store a hash, so a database leak cannot activate accounts.
- **`refresh_token`** (S06): long-lived session token (PP-LOGIN-U02). *Choice:* PostgreSQL, not Redis, so sessions survive a Redis restart. Each token works once.

**Profile module (main database)**

- **`provider_profile`**: public provider info: category, description, logo path (PP SRS §2.3, PP-PROFILE-M01). *Choice:* its key is the account's key, so "exactly one profile per account" is enforced by the database.

**Property module (main database)**

- **`country`**: every country, for the residence list, with a flag for our two service countries (PP-REG-S04, PP-ROOM-S01, D01). *Choice:* one table does both jobs.
- **`city`**: fixed list of cities with time zone (PP-ROOM-S01, D09, D29). *Choice:* a fixed list shared with CP, so city names always match in search and events (E02).
- **`branch`**: one property at one address (PP-ROOM-S01). *Choice:* country is reached through `city`, so it is never stored twice and can never disagree. A branch's city cannot change once it has bookings.
- **`room_listing`**: one kind of room with a quantity and a nightly price in cents (PP-ROOM-S02, E03, E10). *Choice:* available quantity is calculated per date range, never stored (D11).
- **`room_image`**: image rows pointing at files in the file store, Cloudflare R2 (PP-ROOM-S05, A09). *Choice:* files stay out of the database.
- **`amenity`, `room_amenity`**: seven fixed amenity codes and which rooms have them (PP-ROOM-S06, PP-ROOM-M01, D09). *Choice:* a link table, so the database refuses unknown or repeated amenities (E04).
- **`archived_room_listing`**: deleted rooms (PP-ROOM-S04). *Choice:* a real separate table with the same ID, because the SRS says "separate archive table". A "deleted" flag was rejected.

**Discount module (main database)**

- **`discount_package`**: a percentage discount for Premium customers (PP-DISCOUNT-S01, D07). *Choice:* cancel, never delete, so old quotes still make sense.
- **`room_discount`**: which package applies to which room. *Choice:* its own table keyed by room. That gives "at most one package per room" and keeps Discount's data out of Property's table (R2).

**Payment module (main database)**

- **`provider_payment_account`**: the provider's PayPal account, one per provider (PP-MONEY-M01). *Choice:* filled by **Connect with PayPal**, not typed, so a typo can never send customers' money to a stranger; the quote names PayPal's merchant ID as the payee. Its own table owned by Payment, so money details stay out of the public profile.
- **`pms_subscription`**: one row per $200 yearly purchase (PP-PMS-S01). *Choice:* "expired" is not a stored status. It is `period_end < today`, so no job has to flip it.

**Booking module (one copy per booking database)**

- **`price_quote`**: the locked price and the 15-minute room hold (D03, D04). *Choice:* it lives next to bookings, so "is the room free?" is one query under one lock (R3, E06).
- **`booking`**: the reservation, our Primary Resource (PP SRS §2.6, PP-BOOK-S01). *Choice:* it copies provider, branch and room names and the price at sale time (R4), and three unique fields stop double booking by retry (D19).
- **`return_payout`**: one row per attempt to send money back (PP-MONEY-M02/M03, E08). *Choice:* every payout links to its quote, and the booking link is optional, so the same table covers a cancellation and a booking that failed after payment (D04). Owned by Booking, not Payment, because it must be saved in the same transaction as the cancellation.
- **`outgoing_message`**: notices waiting to go to CP (D20). *Choice:* it sits in the booking database so the notice and the change it reports are saved together or not at all (R3). It links to the quote, so payout news still reaches CP when no booking was made.

**Common (main database)**

- **`shedlock`** (S04): lets only one backend copy run each timed job. Plumbing, not a business entity.

**Modules that own no tables:** Search (reads through other modules), Rating (owns only the Redis cache), Event.

### 3.4 Rules the database enforces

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

### 3.5 Feature coverage (M1-P01)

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

`[PLACEHOLDER: exact Java interface names and method lists per module. Not written yet.]`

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

- PP and CP each run on Render and talk over the network (DEP-M01, A17). `[CHECK]` Dr. Tri to confirm separate Render services count as separate machines.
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

`[PLACEHOLDER: Render plan per service and web addresses.]`

### 4.8 Required C4 diagrams (ARCH-D01–D06)

Rules for all six: C4 notation; consistent level of detail; other containers, CP and external systems drawn as plain boxes with no insides (ARCH-D04); every box has a short responsibility and its technology; every arrow names its channel, REST or Socket (ARCH-D05); boundaries match the modules and folders in this report (ARCH-D06).

> **[PLACEHOLDER — DIAGRAM]** Backend container diagram · file: docs/diagrams/backend-container.drawio.png · owner: [PLACEHOLDER: slice] · must show:
> - PP subsystem boundary; CP as one outside box (ARCH-D01)
> - Render router, the backend (two instances), main database, two booking databases, two Redis
> - External systems used directly: PayPal, email service, Google, Cloudflare R2 (image files)
> - Partner connections: REST both ways, STOMP socket for event suggestions, each labelled (ARCH-D05)
> - The nine modules named inside the backend box, without internals (ARCH-D04)

> **[PLACEHOLDER — DIAGRAM]** Frontend container diagram · file: docs/diagrams/frontend-container.drawio.png · owner: [PLACEHOLDER: slice] · must show:
> - Receptionist, browser, the React website container and the backend as one box (ARCH-D01)
> - The layers: UI, hooks, services, state (FE-L01–L05)
> - `components/common` and the seven feature folders (FE-M01–M03)
> - REST to `/api/v1`; the live connection for booking updates (S09); Google sign-in redirect (S07)

> **[PLACEHOLDER — DIAGRAM]** Backend component diagram: Booking · file: docs/diagrams/backend-component-booking.drawio.png · owner: [PLACEHOLDER: slice] · must show:
> - Inside Booking: website controller, partner controller, public interface, services (quote, booking, cancellation, notices), repositories, shard router (ARCH-D02)
> - Internal calls between those parts
> - Partner: CP calling BOOK-00/01/02/03/05; Booking sending BOOK-04 to CP
> - External system: PayPal, reached through the Payment module
> - Receiving elements: both booking databases; Property, Discount and Payment as plain boxes (ARCH-D04)

> **[PLACEHOLDER — DIAGRAM]** Backend component diagram: Payment · file: docs/diagrams/backend-component-payment.drawio.png · owner: [PLACEHOLDER: slice] · must show:
> - Inside Payment: webhook controller, website controller (PMS), public interface, PayPal client, PMS service, repository (ARCH-D02, A15)
> - External system: PayPal Orders, Payouts and webhook, each arrow labelled REST
> - Partner: payout results reach CP as a notice, through Booking `[CHECK]` (ARCH-D02 needs a partner path; Payment's is indirect)
> - Receiving elements: main database (`pms_subscription`); Booking as a plain box

> **[PLACEHOLDER — DIAGRAM]** Frontend component diagram: Bookings · file: docs/diagrams/frontend-component-bookings.drawio.png · owner: [PLACEHOLDER: slice] · must show:
> - Inside `features/bookings`: UI files, subcomponents, hooks, service file, styles (ARCH-D03, FE-M02)
> - Which common components it uses (FE-M01)
> - Path: UI → hook → service → backend `/api/v1`; hook → `state/` (FE-L05)
> - The live update path (S09) and its receiving hook

> **[PLACEHOLDER — DIAGRAM]** Frontend component diagram: Property · file: docs/diagrams/frontend-component-property.drawio.png · owner: [PLACEHOLDER: slice] · must show:
> - Inside `features/property`: branch and room UI, room form, image upload, hooks, service file, styles (ARCH-D03, A16)
> - How it relates to Bookings (bookings show rooms)
> - Path: UI → hook → service → backend `/api/v1`; image upload as its own arrow

---

## 5. Feature Walk-Throughs (M1-P02)

Each trace names: frontend part → backend module → data store → partner or external call. The brief asked for five traces but listed six, so all six are here. Website routes under `/api/v1` are not named because they are not defined yet: `[PLACEHOLDER: website endpoint list]`.

### (a) Provider registers, activates and logs in

1. The receptionist fills in the registration form (`features/auth` UI → hook → service).
2. **Auth** checks the password, email and phone rules and rejects duplicates (PP-REG-M01–M03, PP-REG-S02).
3. Auth saves `provider_account` with status `PENDING_ACTIVATION`, the hash of the activation token and an expiry 24 hours ahead (main database).
4. Auth sends the activation email through the email service (PP-REG-S03, A10).
5. `[CHECK]` The docs do not say when the `provider_profile` row is created (at registration, or on first profile save).
6. The receptionist opens the link. Auth finds the hash, marks the token used and sets the account `ACTIVE`.
7. The receptionist logs in with email or phone plus password (PP-LOGIN-S01).
8. Auth checks the lockout counter in **Redis: login**. Five failures in 60 seconds, counted together for email and phone, block the account (PP-LOGIN-M02).
9. On success Auth returns an encrypted access token (JWE) carrying the user ID and the role `PROVIDER` (PP-LOGIN-M01, PP-LOGIN-S02), plus a refresh token whose hash is saved in `refresh_token` (S06).
10. The frontend keeps the login state in the small store in `state/` (A14). `[CHECK]` Where the browser keeps the two tokens is not stated.
11. On logout Auth puts the access token's ID in Redis: login until it would have expired, and marks the refresh token revoked (PP-LOGIN-M03/M04).

**Google variant (S07):** after Google sign-in the user fills in the missing fields. Only then is the account row created, with no password (PP-REG-U02).

### (b) Provider adds a room with amenities and a discount

1. The receptionist opens a branch and fills in the room form (`features/property` UI → hook → service).
2. **Property** checks the branch belongs to the logged-in provider (`branch.provider_id`).
3. Property saves `room_listing` and one `room_amenity` row per chosen amenity (main database). The database refuses unknown amenity codes (R7).
4. Uploaded images are resized to at most 1280 px wide and saved in **Cloudflare R2**. Property saves one `room_image` row per file, holding the file's key. Limits: 10 images, 5 MB each (A09).
5. Property rebuilds the room's `search_text` (PP-SEARCH-M01). `[CHECK]` Whether this happens in the same request or shortly after is not stated; the docs accept "a few seconds' delay" for some changes.
6. The receptionist creates a package in `features/discounts`. **Discount** saves `discount_package` with a percent from 1 to 100 (D07).
7. The receptionist assigns the package to the room. Discount asks Property, through its public interface, that the room belongs to this provider `[CHECK]`, then saves `room_discount`. Assigning a second package replaces the first, because the table is keyed by room.
8. From now on new quotes for that room use the discount for Premium customers. Existing quotes and bookings do not change (R4, D07).

### (c) Customer searches

1. The customer searches in CP. CP's backend calls SEARCH-01 on `/partner/v1` with its signed pass (D21).
2. Render's router sends the request to a backend instance. The pass is checked on the partner path (A06).
3. **Search** asks **Property** for matching rooms in the **main database**: typed words against `search_text`, filters as "any of" inside a group and "all of" between groups (D10, PP-SEARCH-M01).
4. Availability for the dates is: quantity − rooms in overlapping pending or confirmed bookings − rooms in live holds (D11). This count runs in the one booking database for that city's country (D27). `[CHECK]` The docs list Search as calling Property, Discount and Rating only; the availability count must come from Booking's public interface.
5. Search asks **Rating** for the ratings of the providers on this page.
6. Rating reads **Redis: cache**. For providers not found it makes one RATING-02 call to CP, stores each answer for 10 minutes and returns them (D13, BE-M08).
7. Search returns up to 20 results and a `nextCursor`, or `null` on the last page (D12, PP-SEARCH-M02).
8. `[CHECK]` One result is one provider or one branch: undecided (D08). Review comments are not in our results (D14); CP's contract proposal still has them.
9. `[CHECK]` What search returns when CP is down and a rating is not in the cache is not stated.

### (d) Quote → pay → book → receptionist approves → CP notified

1. CP calls BOOK-00 with room, dates, room quantity, guests, customer ID and membership tier (D03, D25).
2. **Booking** asks **Property** for the room's price, names and country, and **Discount** for the package on that room.
3. Booking picks the booking database for that country. In one transaction it takes the per-room lock, counts bookings and live holds, and saves `price_quote` with the totals and `expires_at` = now + 15 minutes (D04, D11). It checks rooms ≤ adults + children (PP-BOOK-S02).
4. Booking returns the quote ID, the total, the discount breakdown and the payee: the provider's PayPal merchant ID, read from `provider_payment_account` through the Payment module (connected earlier with Connect with PayPal).
5. CP runs the PayPal sandbox checkout for exactly that total (D02).
6. CP calls BOOK-01 with the quote ID, request ID, PayPal payment reference, customer contact fields and payout email.
7. Booking reads the prefix of the quote ID and opens the right database. **Payment** confirms the payment with **PayPal** and that the amount equals the quote total (D03; errors `PAYMENT_NOT_VERIFIED`, `PAYMENT_AMOUNT_MISMATCH`, D26).
8. In one transaction Booking marks the quote consumed and saves `booking` as `PENDING` with the copied names and amounts (R4). The three unique fields reject a repeat (D19). A repeat of the same request returns the original booking.
9. **Rare fallback:** the hold expired and the room is gone. Booking starts a return payout (trace e, from step 4) and replies `409 ROOM_NOT_AVAILABLE` with the payout reference (D04).
10. The new booking appears in the receptionist's list, newest pending first (PP-ROOM-M02), pushed over the live connection without a refresh (S09).
11. The receptionist approves (`features/bookings` UI → hook → service → `/api/v1`).
12. In one transaction in that booking database, Booking sets `CONFIRMED` and `decided_at`, and saves an `outgoing_message` of type `BOOKING_CONFIRMED` (D20, R3).
13. A timed job, run by one backend copy at a time (`shedlock`), sends the notice to CP as BOOK-04 with our pass. If CP does not answer, it retries after 10 s, 30 s, 1 min and so on, up to 10 tries. CP ignores repeats by notice ID (D20).

### (e) Cancel → return payout → PayPal notice → CP notified

1. The customer cancels in CP (CP calls BOOK-03), or the receptionist cancels on the PP website.
2. **Booking** opens the database named by the booking ID's prefix.
3. Booking checks the rule: the customer may cancel until the day before check-in, the receptionist any time before check-in, in the property's local date (D06, D29). `[CHECK]` The time zone is on `city` in the main database, so Booking must ask Property for it. Too late gives `BOOKING_NOT_CANCELLABLE`.
4. In one transaction Booking sets `CANCELLED`, `cancelled_by` and the reason, saves `return_payout` attempt 1 as `PENDING` for the full amount, and saves an `outgoing_message` of type `BOOKING_CANCELLED`.
5. Booking asks **Payment** to send the payout. Payment calls **PayPal Payouts** with the payout's own ID as reference and the booking's payout email (PP-MONEY-M02). This is a new payment, not a refund of the original. `[CHECK]` We assume this call is made after the transaction commits.
6. The notice job tells CP the booking is cancelled, with the payout shown as pending (PP-MONEY-M03).
7. PayPal calls our webhook when the payout succeeds or fails. **Payment** checks PayPal's signature (D05).
8. Payment passes the result to Booking's public interface. The `US-`/`CA-` prefix on the payout ID names the database.
9. In one transaction Booking sets the payout to `SUCCEEDED` or `FAILED` with PayPal's failure cause, only if it is still `PENDING`, and saves an `outgoing_message` of type `PAYOUT_UPDATED`. A repeated webhook changes nothing.
10. The notice job sends the result to CP (PP-MONEY-M03).
11. **Safety net:** a timed job asks PayPal once about any payout still `PENDING` after 10 minutes (D05).
12. `[CHECK]` Who starts attempt 2 after a failed payout (the receptionist or a job) is not stated.

### (f) Event suggestion over the live connection

1. CP's backend keeps a STOMP connection open to PP, signed in with its pass (D21, D23, A11).
2. A Premium customer saves a favourite event. CP calls EVENT-01 with the event, its city and a request ID.
3. **Event** replies "accepted" with the request ID.
4. Event asks **Property** (or Search) for candidates in that city from the **main database**, and **Rating** for their ratings (Redis: cache, or RATING-02 to CP).
5. Event ranks them: higher rating, then more reviews. No-review providers rank last. It keeps 0, 1 or 2 (D24). `[CHECK]` The last tie-break differs: ours is "older provider", CP's is "lower price".
6. Event pushes the EVENT-02 message on topic `event.recommendations` with the same request ID. For each entry: price per night (cheapest room), logo URL, type, name and overall rating (PP-EVENT-S02, PP-EVENT-M01). PP sends no customer details.
7. CP matches the request ID and decides which customers see it.
8. `[CHECK]` Ranking per branch or per provider waits on D08.
9. `[CHECK]` With two backend copies (S04), CP's connection is on one copy but EVENT-01 may land on the other. The docs do not say how the message reaches the copy that holds the connection. The same question applies to receptionist updates (S09).

---

## 6. Quality Attributes (M1-P03)

Two advantages and two limitations for each quality, each with an example from this system.

### 6.1 Maintainability

| | Point | Concrete example | Source |
|---|---|---|---|
| + | Module boundaries are checked by the build | If Search code reads Property's `internal` classes, the Modulith test fails before merge | A05, BE-M03/M04 |
| + | Each rule is written once | The price formula exists only in Booking's quote. CP shows and charges our number, so a formula change touches one place. | D03 |
| − | Booking tables exist twice | Every schema change to `booking` must run on the USA and the Canada database and stay identical. The routing code is ours to maintain. | A03, BE-M07 |
| − | Copied facts and cross-module database links | Provider, branch and room names are copied into `booking`, so their meaning lives in two places. Inside the main database, foreign keys cross modules, so a table change in Property can break Discount. | R4, entities-rationale §3 |

### 6.2 Extensibility

| | Point | Concrete example | Source |
|---|---|---|---|
| + | Fixed lists are data | An eighth amenity is one new `amenity` row. No code or schema change. | R7, E04, D09 |
| + | Modules follow feature groups | Live receptionist updates (S09) needed no new table and reused the live connection the Event module already runs. | A04, A11, S09 |
| − | Discounts are deliberately narrow | Percentage only and one package per room. A "$20 off" or stacked offer needs a schema change and a new formula. | D07 |
| − | One account, one role | There is no role column and one login per provider. Adding staff accounts with different rights changes the account table and the token. | PP-REG-S01, entities-rationale §4.3 |

### 6.3 Resilience

| | Point | Concrete example | Source |
|---|---|---|---|
| + | Notices cannot be lost | "Booking confirmed" is saved in the same transaction as the status change, then retried up to 10 times. CP can restart mid-demo and still get it. | D20, R3 |
| + | A backend copy can fail | Two identical instances sit behind Render's router. If one fails its health check, bookings from the website and from CP still work. | S04, PP-BOOK-U01, R8 |
| − | One main database | Both backend instances use the same main database. If it stops, login, rooms and search all stop. There is no database copy. | A17, entities-rationale §2 |
| − | Some paths depend on the partner being up | CP's "my bookings" page asks PP each time, so it fails when PP is down. Our search needs CP for ratings that are not in the cache. | D17, D13 |

### 6.4 Scalability

| | Point | Concrete example | Source |
|---|---|---|---|
| + | Bookings are split by country | A receptionist's list and every availability count touch only one of the two booking databases. | D27, BE-M07 |
| + | The backend holds no state | Sessions are in Redis and PostgreSQL, files in Cloudflare R2, so more backend instances can be added on Render. | R8, S04 |
| − | Rooms and search are not sharded | All search reads hit the single main database. More backend copies do not help there. | S10 (shard-only search skipped), entities-rationale §2 |
| − | Cross-shard work and a fixed split | A customer's booking list and the notice job ask both databases and merge. The split is by country, so if one country grows much larger it cannot be rebalanced without changing the key. | D27 |

### 6.5 Security

| | Point | Concrete example | Source |
|---|---|---|---|
| + | Partner and website traffic are separated | `/partner/v1` accepts only CP's signed pass, which expires in about a minute. `/api/v1` accepts only a receptionist's token. Neither works on the other path. | A06, D21, INT-M03 |
| + | Secrets are stored and scoped carefully | Access tokens are encrypted (JWE) and revocable through the dedicated Redis. Activation and refresh tokens are stored as hashes. The password hash is in a table the profile code never loads. | PP-LOGIN-M01/M03/M04, E01, BE-M05 |
| − | We trust what CP tells us | PP no longer checks membership with CP. If CP's signing key leaked, a caller could claim Premium for any customer and get the discount. | D25 |
| − | One process, shared data access | All modules run in one application. Module rules are checked at build time, not at run time, so a flaw in one module can reach every table. `[CHECK]` Also undefined: what happens to revoked tokens and lockouts if Redis: login restarts. | BE-M01, PP-LOGIN-M04 |

### 6.6 Performance

| | Point | Concrete example | Source |
|---|---|---|---|
| + | Ratings are cached and fetched in bulk | One request to CP per search page instead of 20, and none at all when the ratings are in Redis. | D13, BE-M08 |
| + | Hot paths avoid lookups | One indexed `search_text` column answers multi-field search. The ID prefix names the booking database with no lookup. | PP-SEARCH-M01, E09 |
| − | Ratings can be 10 minutes old | A new review may not change search order or event top-two for up to 10 minutes. | D13, D28 |
| − | Availability is computed on every search | Rooms come from the main database and the counts from a booking database, so it is two steps with no join. Search results are not cached. Checkout also costs one extra request (the quote). | D11, D28, D03 |

---

## 7. Partner Integration Summary

All REST paths are relative to `/partner/v1`, over HTTPS (D22), with a signed pass on every call (D21). Paths come from the contract (`api-contract`, v0.3). The "after our decisions" column follows [api-contract-conflicts.md](api-contract-conflicts.md).

| ID | Endpoint | Provides | Calls | Channel | After our decisions | CP proposal differs? |
|---|---|---|---|---|---|---|
| SEARCH-01 | `POST /providers/search` | PP | CP | REST | Keep. Codes not display text (D09). 20 per page (D12). | **Yes.** CP added review comments; we drop them (D14). Row per provider or branch is open (D08). |
| SEARCH-02 | `GET /providers/{providerId}/rooms` | PP | CP | REST | Keep; may become `/branches/{branchId}/rooms` | Open (D08) |
| SEARCH-03 | `GET /rooms/{roomId}` | PP | CP | REST | Keep. CP's added fields accepted. | No |
| BOOK-00 | `POST /bookings/quote` | PP | CP | REST | Keep. Add `membershipTier`. Write the "room gone after payment" rule (D04). | **Yes.** Contract says PP verifies membership through MEMBER-01 and uses DISCOUNT-01. |
| BOOK-01 | `POST /bookings` | PP | CP | REST | Keep. Add repeat rules (D19). Quote values win. | Gap only |
| BOOK-02 | `GET /bookings/{bookingId}` | PP | CP | REST | Keep, using the one shared `BookingDetail` (D18) | **Yes.** Contract has four booking shapes. |
| BOOK-03 | `POST /bookings/{bookingId}/cancellation-requests` | PP | CP | REST | Keep. Add receptionist rule, full amount, `cancelledBy` (D06). | Gap only |
| BOOK-04 | `POST /booking-outcomes` | CP | PP | REST | Keep. Add save-then-retry rule (D20). | Gap only |
| BOOK-05 | `GET /customers/{customerId}/bookings` | PP | CP | REST | Keep. Used for "my bookings" and review eligibility (D15, D17). | **Yes.** Contract says CP keeps a local copy; we say PP holds the only copy. |
| REVIEW-01 | `POST /reviews/eligibility-check` | PP | CP | REST | **Remove** (D15) | **Yes.** Still in contract. |
| RATING-01 | `GET /providers/{providerId}/ratings` | CP | PP | REST | Keep for the statistics page | Open (D16: percentage denominator) |
| RATING-02 | `POST /rating-summaries/batch` | CP | PP | REST | Keep. We cache 10 min (D13). | **Yes.** CP added comments here too (D14). |
| DISCOUNT-01 | `GET /rooms/{roomId}/discount-policy` | PP | CP | REST | **Remove**, or keep for display only (D03, D07) | **Yes.** Still in contract. |
| MEMBER-01 | `GET /customers/{customerId}/membership` | CP | PP | REST | **Remove** (D25) | **Yes.** Still in contract. |
| EVENT-01 | `POST /events/recommendation-requests` | PP | CP | REST | Keep. Cut `searchUrl`. | No |
| EVENT-02 | topic `event.recommendations` | PP | CP | Socket (STOMP over WebSocket; PP hosts) | Keep. Add technology, address, sign-in, reconnect (D23). | **Yes.** Last tie-break: ours "older provider", CP's "lower price" (D24). |

**Other differences that touch every endpoint:**

- Examples use Vietnam and VND. Ours are USA/Canada and USD (D01).
- Fixed values are display strings in the contract. Ours are codes (D09).
- Error names and paging limits are "to be agreed" in the contract. Ours are fixed (D26, D12).
- Dates: check-in and check-out are the property's local dates (D29).

**Calls that are not part of the partner contract:** PayPal Orders check, PayPal Payouts, PayPal webhook into PP (D05), Google sign-in (S07), activation email (A10).

`[PLACEHOLDER: contract version that carries these changes (v0.4 per api-contract-conflicts.md) and the date CP accepted it.]`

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

`[PLACEHOLDER: lecturer's answer on whether single Ultimo items earn marks (S01).]`

---

## 9. Open Items

| # | Item | What it blocks | Owner / due |
|---|---|---|---|
| 1 | **D08 Branches in search:** one result per branch or per provider | SEARCH-01, SEARCH-02, EVENT-02, BOOK-00 shapes; trace (c) step 8; trace (f) step 8. No table change. | Team, 28 Nov 2026 |
| 2 | **D16 Rating statistics:** percentage out of reviews in that star group (ours) or reviews that rated the subcategory (CP) | RATING-01 shape; the statistics page. Nothing in PostgreSQL. | Team, 28 Nov 2026 |
| 3 | **D14 risk:** CP's reading of PP-SEARCH-S02 ("comments" in search) matches the SRS literally. A marker may count dropped comments as missing. | SEARCH-01, RATING-02. If we give in, comments ride in the rating cache; still no table. | Team / CP |
| 4 | **Lockout length** (PP-LOGIN-M02 asks us to document it). Proposal: 15 minutes, in Redis. Recovery policy also needed. | Trace (a) step 8 | Team |
| 5 | **D24 last tie-break:** "older provider" or "lower price" | EVENT-02 | Team / CP |
| 6 | **Provider's PayPal payee account**: resolved. Connected through Log in with PayPal and stored as `provider_payment_account` (entities-rationale.md §4.14). Tested on staging only, with sandbox credentials. Known limit: return payouts are sent from one platform sandbox account acting for the provider. | Trace (d) step 4; PP-MONEY-M01 | S5 to confirm the sign-in scope `[CHECK]` |
| 7 | **Live messages with two backend copies** (S04 with D23 and S09) | Trace (f) step 9; trace (d) step 10 | `[CHECK]` Team |
| 8 | **Who supplies availability to Search** (Booking's interface is not in Search's listed calls) | Trace (c) step 4; module table in 4.1 | `[CHECK]` Team |
| 9 | **Receptionist "reject":** D11 mentions rejected bookings, but the status list is only `PENDING`, `CONFIRMED`, `CANCELLED`. We assume reject = cancel by receptionist, with a payout. | Trace (e) | `[CHECK]` Team |
| 10 | **One live hold per customer per room** (D04) is not in the list of enforced rules | Section 3.4 | `[CHECK]` Team |
| 11 | **Payout retry:** who starts attempt 2; payout call timing relative to the commit | Trace (e) steps 5 and 12 | `[CHECK]` Team |
| 12 | **Redis: login restart:** effect on revoked tokens and lockouts | Section 6.5 | `[CHECK]` Team |
| 13 | **Smaller assumptions:** when `provider_profile` is created; where the browser keeps tokens; `search_text` refresh timing; search behaviour when CP is down and the cache is empty; time zone lookup on cancel; ownership check in Discount; what happens to a notice after 10 failed tries | Traces (a), (b), (c), (e) | `[CHECK]` Team |
| 14 | **PMS scope:** does PP-PMS-S01's evidence need a partner squad at Medium? | `pms_subscription` only records the entitlement today | Lecturer (D31) |
| 15 | **Outside checks:** USA + Canada is inside our sub-region (D01); Payouts is enabled on the sandbox business account (D02); CP agrees to use a STOMP client (A11) | D01, D02, D23 | Team / CP |
| 16 | **Six C4 diagrams and the system context diagram** are not drawn | Section 4.8; M1-D01 | `[PLACEHOLDER: owners]` |

---

## 10. Appendix: Requirement → Section Map

| Requirement | What it asks | Answered in |
|---|---|---|
| M1-D01 | Design report, complete data model, C4 diagrams; explain entities, relationships, coverage | This report; section 3; section 4.8 (diagrams are placeholders); [entities-rationale.md](entities-rationale.md) |
| M1-D02 | Project Charter, API contract, task records, stand-up minutes, sprint review, contribution declaration | Outside this report. `[PLACEHOLDER: links to the Project Charter, contract version, board and minutes]` |
| M1-P01 | Data model supports the required features | Section 3.5 |
| M1-P02 | Trace feature workflows through layers, modules, data stores, partner and external systems | Section 5 (six traces); section 4.8 container diagrams |
| M1-P03 | Two advantages and two limitations for six qualities | Section 6 |
| M1-P04 | Clear, consistent presentation materials | Glossary in section 1; `[PLACEHOLDER: slides]` |
| ARCH-D01 | One backend and one frontend container diagram | Section 4.8, placeholders 1–2 |
| ARCH-D02 | Two backend component diagrams with partner and external paths | Section 4.8, placeholders 3–4 (Booking, Payment; A15) |
| ARCH-D03 | Two frontend component diagrams | Section 4.8, placeholders 5–6 (Bookings, Property; A16) |
| ARCH-D04 | Consistent abstraction levels | Section 4.8, shared rules |
| ARCH-D05 | Responsibilities, technology, channels | Section 4.8, shared rules; channels in sections 2 and 7 |
| ARCH-D06 | Diagrams match the chosen architecture and boundaries | Section 4.8, shared rules; sections 4.1, 4.6 |
| BE-M01 | Modular monolith, bounded contexts | Section 4.1 |
| BE-M02 | Layer access rule | Section 4.2 |
| BE-M03, BE-M04 | External and internal service APIs through interfaces | Sections 4.1, 4.2 |
| BE-M05, BE-M06 | DTOs; internal and external kept apart | Section 4.2 |
| BE-M07 | Shard the Primary Resource | Sections 3.2, 4.4 |
| BE-M08 | Redis caching with stated expiry | Section 4.5 |
| FE-L01–L05 | UI, hook, service and state layers | Section 4.6 |
| FE-M01–M03 | Common components; packaged feature components | Section 4.6 |
| DEP-M01, DEP-M02 | Multiple machines; everything in Docker | Section 4.7 |
| INT-M01 | Consume the real partner's data over REST | Sections 4.5, 7 (RATING-01/02) |
| INT-M02 | Provide the partner what it needs | Section 7 |
| INT-M03 | Only the trusted partner may call | Sections 4.3, 6.5 |

**Source documents:** [entities-rationale.md](entities-rationale.md) · [decisions.md](decisions.md) (D01–D31) · [entities-architecture.md](entities-architecture.md) (E01–E11, A01–A19) · [stretch-goals.md](stretch-goals.md) (S01–S10) · [api-contract-conflicts.md](api-contract-conflicts.md) · [executive-summary.md](executive-summary.md) · `CommonRequirements_v1.0`, `ProviderPortalSRS_v1.0`.
