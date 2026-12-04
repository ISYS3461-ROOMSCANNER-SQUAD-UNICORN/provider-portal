## 1. Team and Scope

| | |
|---|---|
| **Subsystem** | Provider Portal (PP) of RoomScanner |
| **Squad** | Squad Unicorn (GitHub organisation `ISYS3461-ROOMSCANNER-SQUAD-UNICORN`) |
| **Partner team** | Customer Portal (CP) |
| **Members** | Luong Anh Huy (`LAnh-Huy`): S1 Accounts, Security and PMS · Nguyen Dinh Song An (`s4053653`): S2 Rooms, Branches and Discounts · Nguyen Dinh Lam (`XwolveX`): S3 Search, Ratings and Events · Huynh Quang Dong (`quangdong26`): S4 Booking · Nguyen Phan Duc Anh (`billybean93`): S5 Payments and Cancellation |
| **Date** | 4 December 2026 (Milestone 1 submission) |
| **Level chosen** | Medium in every requirement group, plus the stretch items in section 8 |
| **Service countries** | USA and Canada. All prices are in US dollars. |

**Authorship.** Each slice owner designed their slice and wrote its content: tables, walk-through and quality attributes. Each section names whose content it holds.

**Use of AI.** We used Claude (Anthropic 2026) to check our design against the requirements, compare options for open decisions, draft and edit text in this report and our decision log, review sections for consistency with each other, and turn our designs into draw.io diagram files. The team made every design decision: decisions D01–D31 were agreed in team meetings and with CP, and every change was reviewed in a pull request before it was merged. We kept our prompts and the outputs, and can provide them on request, as the RMIT Library AI guidelines advise (RMIT University Library 2026).

**How to read it.** Each design decision is stated together with the requirement that forces it and the alternative we rejected. Requirement IDs (e.g. `BE-M07`, `PP-MONEY-M02`) refer to the Common Requirements (RMIT University 2026a) and the PP SRS (RMIT University 2026c), and what CP needs from us to the CP SRS (RMIT University 2026b); decision numbers (e.g. D27) refer to our decision log, `decisions.md`. Every table and column is justified field by field in `entities-rationale.md`.

**Terms we use**

| Term | Meaning |
|---|---|
| Quote | A saved price lock that also holds the rooms for 15 minutes while the customer pays (BOOK-00) |
| Return payout | The new PayPal payment a provider sends a customer after a cancellation. PP-MONEY-M02 requires it to be separate from the original payment, not a refund of it. |
| Notice | A message PP delivers to CP whenever a booking or return payout changes (BOOK-04) |
| Partner token | The short-lived signed token each of PP and CP attaches to its calls to the other (D21) |

---

## 2. System Overview

The Provider Portal is the half of RoomScanner that accommodation providers use to run their business. A provider's receptionist registers, lists branches and rooms, sets discounts, and approves or cancels bookings. The Customer Portal, built by our partner team, is the half customers use. CP keeps no rooms or bookings of its own: when a customer searches, books or cancels, CP asks PP. PP is therefore the single owner of providers, rooms, prices and bookings, and CP is the single owner of customers, memberships, reviews and events.

**Who uses PP**

| User | How | What for |
|---|---|---|
| Receptionist (one account per provider) | PP website | Register and log in, manage branches and rooms, set discounts, approve or cancel bookings, view rating statistics, pay the yearly PMS subscription |
| CP backend, acting for customers | Partner REST API and one STOMP connection | Search, room details, quotes, bookings, cancellations, booking lists, event suggestions |

**Other systems PP talks to**

| System | PP gives | PP gets | Channel |
|---|---|---|---|
| Customer Portal | Search results, rooms, quotes, bookings, cancellations, notices, event suggestions | Rating summaries (to rank event suggestions), rating statistics and comments (for the receptionist) | REST/JSON over HTTPS with partner tokens both ways; one STOMP-over-WebSocket connection for event requests and replies |
| PayPal (sandbox) | Instructions on the provider's behalf | Payment confirmation, return payouts sent from the provider's account, payout status, PMS fee | REST/JSON over HTTPS |
| Email delivery service | Nothing | Activation emails | SMTP; the provider is chosen in Milestone 2 |
| Google | Nothing | Identity for Google sign-in (stretch S07) | OAuth 2.0 authorization code flow |
| Cloudflare R2 | Nothing | Logo and room image storage (Cloudflare n.d.) | S3-compatible API over HTTPS |

![System context diagram](diagrams/system-context.drawio.png)

**Six choices that shape the design.** The rest of the report follows from these.

1. **Modular monolith with one-way dependencies.** BE-M01 asks for modules as bounded contexts. We build one Spring Boot application with nine modules that follow the SRS feature groups (section 4.1 maps them). Each module owns its tables, others use only its exposed interface, dependencies point in one direction only, and a Spring Modulith (Spring n.d.a) test fails the build if any of this is broken (section 4.1).
2. **Bookings sharded by branch country.** BE-M07 asks us to shard the primary resource and query only the relevant shards. Quotes, bookings, return payouts and notices live in one database per country (USA, Canada), because a room's bookings must sit together for availability to be counted safely (section 3.2).
3. **Save the change and its notice together, then deliver.** PP-MONEY-S01 and M03 require CP to learn about every booking and payout change. Each notice is written in the same transaction as the change and retried until CP accepts it. Each notice carries the full current booking or payout and its version number, so CP keeps the highest version and order does not matter.
4. **PP never holds booking money.** PP-MONEY-M01 and M02 say the customer pays the provider directly and the provider pays the customer back from its own account. PP only instructs PayPal on the provider's behalf, and every money address comes from PayPal, never from typed input.
5. **Ratings are borrowed, not owned.** CP owns reviews and ratings (PP-RATING-S01 says use CP's statistics, not our own). PP fetches them only where it needs them, to show the receptionist their statistics and to rank event suggestions, and caches them for 10 minutes (BE-M08). Search results carry no ratings; CP adds its own (confirmed by the lecturer on 30 November).
6. **Stateless backend, two instances.** For the backup stretch goal (PP-BOOK-U01), two identical backend instances run behind Render's router. Nothing is held in memory between requests, so either instance can answer any request.

---

## 3. Data Model

This section covers what PP stores, where, and why. It starts with eight modelling rules, then explains each slice's tables. `entities-rationale.md` gives the reason for every field; the two documents and the ER diagram describe the same schema.

![ER diagram of the Provider Portal](diagrams/entities-erd.drawio.png)

The squad data model combines our tables with CP's. Dashed lines are references across the two systems: an ID kept as a plain column with no foreign key behind it. For example, CP's `BOOKING_ORDER.pp_booking_id` holds our `booking.id`.

![Squad data model (PP and CP)](diagrams/squad-data-model.drawio.png)

### 3.1 Eight modelling rules

| # | Rule | Why |
|---|---|---|
| R1 | No requirement, no table. No reason, no field. | Keeps the model small and every column traceable to the SRS (M1-D01). |
| R2 | Each table has exactly one owning module; other modules go through its interface. | Makes the module boundaries of BE-M03/M04 real at the data level, not only in diagrams. |
| R3 | Data that must change together lives in the same database. | One local transaction gives "all or nothing" without distributed transactions. |
| R4 | A booking records the facts at the time of sale (price, names, address, dates). Those never change; only its status fields do. | A room can be renamed or archived without rewriting history. Also needed because a booking shard cannot hold foreign keys into the main database. |
| R5 | Data another module or CP owns is stored as an ID only. No foreign key crosses a module boundary; foreign keys exist only inside one module. | One source of truth per fact. Each module alone writes its rows, so deleting a row never waits on another module's data (section 3.4 shows why this matters). |
| R6 | Short-lived data with an expiry goes in Redis; anything we may have to explain later goes in PostgreSQL. | Redis is fast but is not a record we can audit. |
| R7 | Fixed lists are lookup tables or enums, never free text. | "Montréal" and "Montreal" must match. |
| R8 | The backend keeps nothing in memory between requests. | Lets two instances share the work (PP-BOOK-U01). |

The main database is normalised, so each fact is stored once. Its only deliberate copies are the room row's search column and two filter copies (section 3.5). The booking shards hold the other copy: each booking's record of sale (R4). Each copy is written by the module that owns it and has a stated rule for when it changes.

### 3.2 Where data lives, and why bookings are split by country

| Store | Holds | Why it is separate |
|---|---|---|
| Main database (PostgreSQL) | Accounts, profiles, countries and cities, branches, rooms, amenities, discounts, PMS subscriptions, provider PayPal accounts, job locks | Small, read-heavy reference data used by search. Not sharded. |
| Booking database: USA (PostgreSQL shard) | `price_quote`, `booking`, `return_payout`, `outgoing_message` for US branches | The sharded primary resource (BE-M07) |
| Booking database: Canada (PostgreSQL shard) | The same four tables for Canadian branches | The sharded primary resource |
| Redis: login | Token revocation list, failed-login counts, lockouts, Google sign-in state | PP-LOGIN-M04 requires a dedicated instance. Saved to disk and never evicts keys, so a revoked token cannot come back. |
| Redis: cache | CP rating summaries and statistics, 10-minute expiry | Can be cleared without logging anyone out. No disk: a lost entry is fetched from CP again. |
| Cloudflare R2 | Logo and room image files; PostgreSQL stores only each file's key | Backend instances share no disk. |

**Choosing the shard key.** The operation that must never go wrong is "is a room free, and if so, hold it". We answer it by counting the room's bookings and holds and saving the new hold in one transaction under one lock (section 3.6). That only works if **all bookings of one room live in the same database**. This rules out sharding by customer: two customers booking the same room would sit in different shards, and availability could not be counted in one place.

That leaves keys at the room level or above. We compared provider (hashed) and branch country:

| | Provider (hashed) | Branch country (chosen) |
|---|---|---|
| A room's bookings together | Yes | Yes |
| Receptionist's list | Always one shard | One shard for providers operating in one country, which is almost all of them |
| Customer's list | Both shards | Both shards |
| Shard sizes | Even, except large chains | Uneven: the US will be larger |
| Serving a new country | No change | A new shard for that country; no existing data moves |
| Adding capacity inside one country | Add a shard and move data | Split that country's shard and move data |

We chose country. A request already names the branch, and the branch's city gives its country, so routing needs no extra lookup table; a booking's ID starts with `US-` or `CA-`, so a later call that has only the booking ID goes straight to its shard. A new market gets its own database without touching the others, and an outage of one country's database does not stop bookings in the other. Both keys need data movement to add capacity inside one country, so neither wins there. To meet BE-M07's "query only the relevant shards", the receptionist's list queries only the countries where that provider has branches, which Property knows. The customer's list (BOOK-05) is the only query that reads both shards: a customer may have stayed in both countries, and nothing in the request says which. It runs when a customer opens their bookings or CP checks review eligibility, a few calls per customer, and the two shards are read in parallel. The cost we accept is uneven shard size (section 6.4).

### 3.3 Slice S1: Accounts, security and PMS

*Content: Luong Anh Huy.*

S1 covers registration, email activation, login and lockout, sessions, Google sign-in (stretch), the provider profile and logo, and the yearly PMS subscription. All four tables are in the main database.

| Table | Module | What it holds | Why it exists |
|---|---|---|---|
| `provider_account` | Auth | Email, phone, country of residence, company name, address, password hash, sign-in method, Google ID, status, and the current activation token's hash and expiry | One account per provider, used by the receptionist (PP-REG-S01) |
| `refresh_token` | Auth | One row per 7-day refresh token, stored as a hash, with expiry and revocation time | Renewing 15-minute access tokens without logging in again (stretch S06, PP-LOGIN-U02) |
| `provider_profile` | Profile | Category, description, logo file key | The public face of the provider, kept apart from login data (BE-M05) |
| `pms_subscription` | Payment | One row per $200 yearly purchase: PayPal order, status, start and end date | Shows whether and for which period the provider has paid (PP-PMS-S01) |

**Key choices**

- **Account and profile are separate tables.** The password hash never shares a table with public data, so no profile query can return it. The profile's key is the account's key, so an account can never have two profiles. The profile row is created the first time the receptionist saves the profile; until a provider has a category and verified PayPal keys, it does not appear in search (section 3.5).
- **Registration rules** (PP-REG-M01–M03), checked in the website for quick feedback and again in Auth, which is the check that counts, so a direct API call gets the same `400` with the field named:
  - password: at least 8 characters with a number, a special character and an uppercase letter;
  - email: under 255 characters, exactly one `@`; local part and domain labels use only letters, digits, `-` and `_`; the domain has at least one dot;
  - phone: a valid international dialing code followed by fewer than 13 digits, checked with Google's libphonenumber and stored in E.164 form (`+14155550123`), so registration and phone login compare the same string.
- **Where the website keeps tokens** (open item 8, decided). The access token is kept in memory only, so a script injected into the page cannot read it from storage. The refresh token is an `httpOnly`, `Secure`, `SameSite=Strict` cookie (Mozilla n.d.a): page scripts cannot read it and other sites cannot send it. A page reload uses the cookie to get a new access token.
- **The activation token lives on the account.** The data model review on 27 November removed a separate activation table. The account holds the hash of the one live token and its 24-hour expiry; resending overwrites both, which kills the old link. A table only kept history nobody needed, and Redis would strand accounts if it lost data.
- **Google accounts have no password** (stretch S07). They are found by Google's permanent user ID, not by email, which can change at Google. If the email already belongs to a password account, sign-in is refused instead of silently joining the two.
- **Refresh tokens are in PostgreSQL** (stretch S06). Each refresh token works once; if a used one is presented again, every session of that account is revoked, because reuse means the token was copied. PostgreSQL keeps sessions alive through a Redis restart. Two open tabs share one refresh token, so the website lets only one tab refresh at a time (the browser's Web Locks API; Mozilla n.d.b) and the others read the new token; a legitimate second tab never triggers the reuse rule.
- **The logo is stored at one standard size** (PP-PROFILE-M01): the backend resizes it to 256 × 256 px and compresses it to WebP at quality 80 before storing it in R2; uploads over 5 MB are refused.
- **The PMS fee is PP's own income.** The receptionist approves the $200 on PayPal's page; Payment captures the order into PP's own PayPal sandbox app with PP's keys and saves the subscription year.
- **PMS expiry is calculated, not stored.** A subscription is active while its status is active and its end date has not passed. A stored "expired" status would need a scheduled job and would be wrong between runs.

**Redis: login.** PP-LOGIN-M03 requires logged-out access tokens to stop working, and PP-LOGIN-M04 requires a dedicated Redis for that check.

| Key | Holds | Expires |
|---|---|---|
| `revoked:{tokenId}` | A logged-out access token | When the token would have expired anyway (at most 15 min) |
| `login-fail:{accountId}` | The times of recent wrong passwords (a sorted set); email and phone attempts add up (PP-LOGIN-M02) | 60 s after the last failure |
| `lockout:{accountId}` | Account lock | 15 min |
| `oauth-state:{state}` | Google sign-in state, so either instance can finish the sign-in | 10 min |

**Lockout policy** (PP-LOGIN-M02 asks us to document it): five wrong passwords within any 60 seconds lock the account for 15 minutes; it then unlocks by itself when the key expires. Each failure adds its time to the set, drops entries older than 60 seconds and counts the rest, so the window slides: four failures at the end of one minute and one at the start of the next still lock. A correct password clears the set. If Redis: login is unreachable, logins and logged-in requests are refused with `503`, because we cannot check the revocation list and will not guess.

### 3.4 Slice S2: Rooms, branches and discounts

*Content: Nguyen Dinh Song An.*

S2 covers where providers' properties are, their rooms, room photos and amenities, deleted rooms, and discount packages. All tables are in the main database. Property owns the first eight; Discount owns the last two.

| Table | What it holds | Why it exists |
|---|---|---|
| `country` | Code, name | Only the countries we serve (USA, Canada); search and bookings route by them. A provider's country of residence is any ISO country code, checked against Java's built-in list, and phone codes come from libphonenumber, so Auth needs nothing from Property. |
| `city` | Name, country, time zone | Search and events match by city (PP-SEARCH-S01, PP-EVENT-S02). The time zone decides each property's local dates. |
| `branch` | Provider, name, address, city | A provider can run several properties. Country comes from the city, so it is not stored twice. |
| `room_listing` | Name, bed type, quantity of identical rooms, nightly price, description, search column | One row covers all identical rooms of one type. |
| `room_image` | File key, display order | Several photos per room (PP-ROOM-S03); files are in R2, resized to at most 1600 px on the long side and stored as WebP. |
| `amenity` | Fixed list: Free WiFi, kitchen, washing machine, pets allowed, private bathroom, air conditioning, disabled facilities | Named in the SRS, a fixed classification (PP-ROOM-M01); a table lets us add one with one row. |
| `room_amenity` | Room–amenity pairs | Many-to-many link. |
| `archived_room_listing` | A deleted room, same ID, with its amenities and photo keys kept as lists | PP-ROOM-S04: deleted rooms keep their identity and record. |
| `discount_package` | Name, percentage, active or cancelled | Discounts for Premium customers (PP-DISCOUNT-S01) |
| `room_discount` | Which package applies to which room | At most one package per room |

**Key choices**

- **Free rooms are calculated, never stored.** The answer depends on the dates asked, so any stored number is wrong for every other range. Section 3.5 gives the rule.
- **One row per room type, with a quantity.** No requirement distinguishes two identical physical rooms.
- **Edits that bookings depend on run under the room's lock.** Deleting a room or lowering its quantity goes through Property's "rooms in use" hook, which Booking implements. Booking takes the room's lock in the branch's country shard (the same lock every quote and booking takes, section 3.6), counts the rooms in use: the most rooms taken on any one night from today on, by pending or confirmed bookings and live holds. If the change is allowed, it runs Property's change, which commits in the main database, and only then releases the lock. A room can be deleted only when the count is 0, and its quantity can be lowered only to that count or more, so no sold stay loses its room. Quotes and bookings read the room's quantity and archived state inside the same lock, so none can slip in between the count and the change. This is not a transaction across two databases; the lock only puts them in order. Counting bookings instead of rooms would be wrong: one booking for three rooms would count as one. Name, price, description, photos and amenities can always change; existing bookings keep what they sold (R4). A branch's name and address can be edited; it can be deleted only when it has no rooms; its city is fixed once it has rooms, because their bookings live in that city's country shard.
- **Discount maths.** Prices are whole cents. The discount is the package percentage of the whole stay (nightly price × nights × rooms), rounded half-up to the cent once, so the quote, the booking and CP's payment always show the same figure.
- **Deleting a room archives it in one transaction.** The room is copied to `archived_room_listing` and removed from the live tables together, so it can never be half-moved. Search no longer sees it.
- **Property does not know discounts exist.** The website saves the room, then attaches the discount with a separate call to Discount. When a room is archived, Property announces it and Discount removes its link. `room_discount` holds the room ID with no foreign key (R5); a foreign key would block Property's delete, and a cascading one would let Property delete Discount's rows. This keeps dependencies one-way (section 4.1). The cost: saving a room and attaching its discount are two steps; if the second fails, the receptionist attaches it again.
- **When a discount applies, and what changes do** (PP-DISCOUNT-S02). Eligibility is decided once, when the quote is made, from the membership CP sends with BOOK-00. The quote copies the package ID, its percentage and the discounted amounts, and the booking reaches them through its quote. So changing or cancelling a package never changes an existing quote or booking. A package's percentage cannot be edited; to change it, the receptionist cancels the package and creates a new one, so every quote's package says what it charged. A cancelled package is kept, not deleted, and stops applying to new quotes at once.
- **At most one package per room.** PP-DISCOUNT-S02 speaks of "which policy applies" in the singular; several would need a rule for combining them.

### 3.5 Slice S3: Search, ratings and events

*Content: Nguyen Dinh Lam.*

S3 covers search with filters and paging, the receptionist's rating statistics page from CP's data, and event top-two suggestions. The Search, Rating and Event modules own no PostgreSQL tables: every fact they show already has an owner, so they ask that owner (section 4.1 explains why they are still modules).

| Module | Reads, from whom | Why it owns no table |
|---|---|---|
| Search | Rooms, amenities, branches, cities and the search column from Property (with its copies of category and "can take bookings"); provider name and logo from Profile's public profile; active discount from Discount; free rooms from Booking | Every fact has an owner; the only copies are the ones listed below, each with a refresh rule. |
| Rating | Rating summaries, statistics and comments from CP | CP owns reviews and calculates statistics; PP-RATING-S01 forbids recalculating them. |
| Event | Branches and cheapest prices from Property; provider name, logo, category and joined date from Profile; ratings from Rating | CP owns events and favourites. Nothing about a request is needed after the reply. |

**The search column.** Keyword search across room name, bed type, amenities, provider name and category would otherwise mean matching text across five tables on every search, with no index. City is not in it: it is a required filter of its own. Instead each room has one indexed full-text column (PostgreSQL Global Development Group n.d.b), `search_text`, built from those fields' display labels ("Single/twin bed", "Free WiFi", "Homestay"), so every word of "Single Bed Free WiFi Homestay" can match. It is a deliberate copy, owned by Property:

- rebuilt in the same transaction when the room or its amenities change;
- rebuilt for all of a provider's rooms, a few seconds later, when Profile announces "profile changed" (category) or Auth announces "company name changed" (the name lives on the account).

Two small filter copies sit on each room row for the same reason, so a filtered search stays one indexed query: `provider_category` and `provider_bookable` (true when the provider has a category and verified PayPal keys). Property sets both when a room is created, asking Profile for the category and Payment whether the keys are verified, and refreshes all the provider's rooms when Profile announces "profile changed" or Payment announces "payment account verified". Search shows only bookable providers: CP cannot take payment for a provider without verified PayPal keys.

**How words and filters combine.** PP-SEARCH-M01 asks for "OR semantics", but its own example ("Single Bed Free WiFi Homestay" returns homestays offering a single bed *and* Free WiFi) needs every word to match. We read it as: **each word may match any field** (OR across fields), and **every word must match** (AND across words). So "WiFi" matches an amenity or a room name, and a result must match all five words. Filter values inside one filter are alternatives (hotel or resort). We have asked the lecturer to confirm this reading (open item 9).

**One result per branch** (D08, agreed with CP on 28 Nov), so city, price and free rooms always belong to one property. A branch's **starting price** is its cheapest room's nightly price, with or without dates, and results are sorted by that same price; free rooms are shown beside it. **No ratings or review comments in search results.** The lecturer confirmed on 30 November that the ratings and comments in PP-SEARCH-S02 are for providers to see reviews of their branches, not something CP needs from PP. CP owns them and adds them to its own results, so search never waits on CP.

**Counting free rooms.** For the requested nights (check-out night excluded), count the rooms taken on each night by pending or confirmed bookings and by live quote holds, take the **busiest night**, and subtract it from the room's quantity. A stay needs a room every night, so the busiest night decides. Subtracting every overlapping booking instead would be wrong: with 2 rooms, one booked nights 1–2 and one booked nights 3–4, a request for nights 1–4 must show 1 free, not 0. The count runs on the booking database of the branch's country. We rejected a stored "rooms free per night" table: it would be a second copy of what bookings already say, and it could not be updated in the booking's own transaction.

**Paging (lazy loading, PP-SEARCH-M02).** SEARCH-01 returns 20 branches per page (at most 50) with a `nextCursor`, and, when dates are given, only branches with at least one free room. Rooms and bookings are in different databases, so we cannot filter and page in one query. Search therefore:

1. reads candidate branches from the main database in a fixed order: best keyword match first (when there is a keyword), then lowest starting price, then branch ID to break ties;
2. counts free rooms for that batch in the country's booking database and keeps branches with a free room;
3. reads the next batch until the page has 20 or the candidates run out.

The cursor records where reading stopped, not the last result shown, and carries that position itself, so any instance can serve the next page. SEARCH-01 requires both city and country, so all candidates are in one country and availability always comes from one shard. Results are not sorted by rating, because ratings live in Redis, not in the database; CP may re-sort within a page.

**The rating cache (Redis: cache, owned by Rating)**

| Key | Holds | Expires |
|---|---|---|
| `rating:{providerId}` | Overall rating and review count, used to rank event suggestions. Providers with no reviews are stored too, so we do not keep asking. | 10 min |
| `rating-stats:{providerId}` | Statistics page figures (PP-RATING-M01): overall, service, friendliness and room scores, preset feedback counts | 10 min |

Entries simply expire; CP does not tell us when a review changes, and the SRS states rating displays need no real-time updates. **Comments** on the receptionist's statistics page (PP-RATING-S01) come straight from RATING-01 a page at a time and are not cached: each page is read once, so caching adds nothing. **Search results are not cached**: they depend on dates, filters and live availability.

### 3.6 Slice S4: Booking

*Content: Huynh Quang Dong.*

S4 covers quotes and room holds, creating bookings, repeated requests, receptionist approval, and booking lists. `price_quote` and `booking` live in both booking shards; `shedlock` lives in the main database.

| Table | What it holds | Why it exists |
|---|---|---|
| `price_quote` | Customer and membership, room, dates, guest and room counts, locked price and discount in cents, expiry (15 min), time it was used | Fixes the price before payment and holds the rooms meanwhile (PP-BOOK-S01) |
| `booking` | Its quote, contact and stay details, amounts, payment reference, payer's PayPal account ID, status, version, who cancelled and why, CP's cancel request ID and a hash of its content, workflow-archive time, `updated_at`, and the record of sale: provider, branch and room names and address | The record of what was sold |
| `shedlock` | One row per scheduled job: who holds it and until when | Only one instance runs each scheduled job (Krecan n.d.) |

**Key choices**

- **Holds live in the shard, not Redis.** A hold and a booking must be counted in the same transaction under the same lock, or two customers can both take the last room. PostgreSQL also keeps a record of expired quotes.
- **One lock per room.** Rooms live in the main database, so there is no room row to lock inside the shard. Every quote and every booking insert takes a PostgreSQL advisory lock on the room ID for the length of its transaction (PostgreSQL Global Development Group n.d.a); it needs no table and is released automatically. Whether a hold is still live, and the room's quantity and archived state, are read inside that lock, against the clock at that moment (`clock_timestamp()`), never earlier in the request. Property's room delete and quantity change take the same lock (section 3.4).
- **Rooms requested may not exceed adults plus children** (PP-BOOK-S02); the quote is refused with `422 QUANTITY_EXCEEDS_GUESTS` otherwise.
- **A booking copies names and the address** (R4): the shard cannot reference the main database, and the booking must stay as sold.
- **Approval is a status change only** (PP-MONEY-M01): the customer has already paid.
- **Status changes are guarded and versioned.** Every change is one statement, `UPDATE booking SET status = ?, version = version + 1 WHERE id = ? AND status IN (allowed)`. If it changes no row, another request got there first and the caller gets `409` (on BOOK-03, the contract's `422 BOOKING_NOT_CANCELLABLE`: the booking is already cancelled). So a receptionist's approval and a customer's cancellation cannot both win. The version tells CP which state is newest (section 3.7). A timestamp cannot: PostgreSQL's `now()` is the time a transaction started, so a later change can carry an earlier time.

| From | To | By |
|---|---|---|
| PENDING | CONFIRMED | Receptionist approves |
| PENDING | CANCELLED | Customer cancels, or receptionist declines |
| CONFIRMED | CANCELLED | Customer or receptionist cancels |

- **Workflow archive** (PP-ROOM-M02). The receptionist can archive a cancelled or past booking, or a payment returned with no booking, from the active lists. It sets the archive time and changes nothing else, so the record and its payout stay intact. The receptionist's workflow lists are:

| List | Shows | Order |
|---|---|---|
| Pending | Waiting for approval | Newest first (PP-ROOM-M02) |
| Confirmed | Approved, check-out today or later | Check-in date |
| Cancelled | Cancelled, not archived; also payments returned with no booking (BOOK-01 refused), so a failed payout can be retried | Newest change first |
| Past | Confirmed, check-out before today, not archived | Check-out date, newest first |
| Archived | Archived from the Cancelled or Past list | Archive time, newest first |

**BOOK-01, from quote to booking.** CP sends BOOK-01 after the customer has paid. PP must never create two bookings for one request and never keep money it cannot honour (D04, D19). The database enforces the first part: per shard, a quote, a CP request ID and a PayPal payment reference can each appear on at most one booking. PP then handles each request in this order:

1. **Same request ID?** A booking or return payout with this request ID exists → return it with its stored reply. Same ID with different content → `409 DUPLICATE_REQUEST_CONFLICT`.
2. **Check the payment** with PayPal through Payment, before any lock, so no lock is held across the network. CP puts the quote ID in the PayPal order's `custom_id` when it creates the order (PayPal n.d.b).
   - Not captured, or not paid to this provider → `422 PAYMENT_NOT_VERIFIED`. There is nothing of the provider's to return.
   - `custom_id` is not the quote in this request → `422 PAYMENT_NOT_VERIFIED`, no payout. The payment still belongs to its own quote, so CP must send BOOK-01 again with that quote. This also stops one payment from being used in the other country's shard.
   - Otherwise save the payer's PayPal account ID and continue.
3. **Take the room's lock.**
4. **Inside the lock**, the first case that applies:
   1. This payment already has a booking or return payout → for the same request ID, the stored reply (two copies of one request racing past step 1); for another request ID, `409 PAYMENT_ALREADY_USED`. Either way no second outcome is made.
   2. The quote was already used by another payment → return payout, `409 ROOM_NOT_AVAILABLE`.
   3. Amount or currency differs from the quote → return payout, `422 PAYMENT_AMOUNT_MISMATCH`.
   4. The hold is still live → pending booking. It already reserves the room, so no recount is needed.
   5. The hold has expired → re-read the room and recount. A free room is booked at the quoted price; no free room, or a room archived meanwhile, → return payout, `409 ROOM_NOT_AVAILABLE`.

The rule behind step 4: **every payment captured into the provider's account ends in exactly one outcome, one booking or one return payout**, decided under the room lock so two requests for the same payment cannot both decide. If CP's call times out, CP sends BOOK-01 again with the same request ID until it gets an answer (contract v0.5); step 1 returns the stored outcome, because bookings and return payouts both keep the request ID and a hash of its content. A new quote also replaces the same customer's earlier unused hold on that room. Only holds expire; pending bookings wait for the receptionist.

### 3.7 Slice S5: Payments and cancellation

*Content: Nguyen Phan Duc Anh.*

S5 covers how providers are paid, how a customer's money goes back after a cancellation, and how CP learns each outcome.

**The money rule.** PP-MONEY-M01 says the customer pays the provider directly; PP-MONEY-M02 says the provider returns the money "from its payment account" as a separate payout. So booking money only ever moves between customer and provider. PP never holds booking money and never pays a customer from an account of its own. It instructs PayPal on the provider's behalf, using the provider's own sandbox app keys. The one payment PP receives is the $200 PMS fee, its own income, paid into PP's own PayPal sandbox app.

| Table | Owner and store | What it holds | Why it exists |
|---|---|---|---|
| `provider_payment_account` | Payment; main database | The provider's PayPal sandbox app keys (encrypted) and verified merchant ID | Lets CP's checkout pay the right provider, and lets PP send return payouts from that provider's account |
| `return_payout` | Booking; booking shards | One row per attempt: quote, booking (if any), payment reference, attempt number, amount, payer's PayPal account ID, PayPal batch ID and sent time (empty until sent), status, failure cause, version, workflow-archive time; and, on the first attempt of a payout from a refused BOOK-01, the request ID, a hash of its content and the reply code given | PP-MONEY-M02/M03: a separate payout whose pending, succeeded or failed status and failure cause are reported |
| `outgoing_message` | Booking; booking shards | One row per notice to CP: type, the booking or payout snapshot, attempts, next attempt time, last error, sent time | PP-MONEY-S01/M03: CP is told about every booking and payout change |

**Key choices**

- **The provider gives PP its PayPal keys once.** On the profile page the receptionist enters the sandbox app keys; PP checks them with PayPal, encrypts them, and never shows them again. Only the Payment module can read them. One step gives both directions: where customers pay in, and permission to pay customers back. In production, PayPal's partner programme replaces raw keys with permission tokens and the flow stays the same; a student project cannot get partner approval.
- **Refunds go to whoever paid.** The payer's PayPal account ID comes from PayPal when we confirm the payment (BOOK-01), so nobody types where money goes. A typed email would let one typo send money to a stranger.
- **The payout is saved first, then sent by a job.** Cancelling saves the booking change and an unsent payout row in one transaction. A scheduled job then sends unsent payouts, with our payout ID both as PayPal's batch ID and as the `PayPal-Request-Id` header (PayPal n.d.a, n.d.c). If the instance dies after PayPal accepted a payout but before PP saved PayPal's batch ID, the retry sends the same request ID and PayPal returns the original answer, batch ID included. So it never pays twice and the status can still be checked. If the sandbox instead rejects the repeat as a duplicate (open item 6), PP sets the sent time without a batch ID, which takes it off the sending list and puts it on the team's list to check, so it is still never sent twice. The same job asks PayPal for the status until the payout succeeds or fails. Calling PayPal inside or right after the transaction was rejected: a crash between the save and the call would leave a payout that is never sent.
- **One row per payout attempt.** A retry never erases why the first attempt failed (PP-MONEY-M03). Attempt numbers are unique per payment, so the first payout for a payment can only exist once.
- **Booking owns payouts; Payment talks to PayPal.** A cancellation changes three rows at once (booking, payout, notice), which only one shard can do atomically, and only Booking knows the shards. Payment holds the keys and makes the PayPal calls; it answers Booking's calls directly and never calls Booking back.
- **Notices: saved with the change, delivered until accepted.** Each notice is written in the same transaction as the change it reports. PP tries to send it as soon as that transaction commits, so CP normally hears within a second (PP-MONEY-M03 asks for real-time cancellation notice). If that try fails or the instance dies, a scheduled sender retries with growing gaps (10 s, 30 s, 1 min, … then every 10 min) and **never gives up**; after 10 failures it flags the notice for the team and keeps trying. A notice can be late but not lost. Giving up was rejected: CP records the payout status of a refused booking only from our notices, so a dropped notice would leave it wrong for good, and CP learns of a receptionist's decline or cancellation only when the notice arrives. CP's cached booking list is cleared by each notice and also expires after 10 minutes.
- **Order does not matter.** Each notice carries a stable event ID and the full current booking, which includes its payout, and the booking's version. **The version rises once per transaction that changes the booking or its payout's status**: approving, cancelling (with its new payout), a payout succeeding or failing, a retry creating the next attempt. Saving PayPal's batch ID does not raise it. CP keeps the highest and ignores repeats (BOOK-04; the version field is new in v0.5). The one exception is a payout with no booking (BOOK-01 refused after payment): its notice carries the contract's `returnPayout` with the quote ID, the original payment reference and the payout's own version, which follows the same rule and continues across attempts for that payment (attempt 2 starts after attempt 1's last version), so CP keeps the highest per payment reference. Two different payments for one quote can each be returned, so the quote alone would not tell them apart. A late "confirmed" with version 2 arriving after "cancelled" with version 3 is discarded. CP can always re-read a booking with BOOK-02 or BOOK-05.

**Payout status.** `PENDING` from the moment the cancellation is saved, through sending, until PayPal reports a result; then `SUCCEEDED` or `FAILED` with PayPal's reason. The status changes only if it is still `PENDING`, so a repeated status check changes nothing. Every status change raises the booking's version (or, with no booking, the payout's own) and writes a "payout updated" notice in the same transaction. A failed payout can be retried by the receptionist: from the cancelled booking, or, for a payment returned with no booking, from the same Cancelled list, where it is shown as "payment returned, no booking".

### 3.8 Rules the database enforces

These rules hold even if application code has a bug.

| Rule | How |
|---|---|
| No two accounts share an email, phone or Google ID | Unique on each |
| A provider has at most one profile | Profile key = account ID (a plain ID; Auth owns accounts) |
| A branch is in a known city | Foreign key to `city` (both owned by Property) |
| A room has no unknown or repeated amenity | Two-part key, foreign key to `amenity` |
| A room has at most one discount package | `room_discount` keyed by room |
| One quote, one CP request, one payment → at most one booking | Unique quote, request ID and payment reference on `booking` |
| One CP cancel request → at most one cancellation | Cancel request ID unique on `booking` where it is set |
| One payment → at most one first payout | Unique payment reference and attempt number on `return_payout` |
| One BOOK-01 request → at most one payout | Request ID unique on `return_payout` where it is set (first attempt only) |
| A PayPal merchant is linked to at most one provider | Unique merchant ID |
| One PayPal order pays for at most one PMS year | Unique order ID |
| A notice exists if and only if its change was saved | Same shard, same transaction |
| Two customers cannot both take the last room | Advisory lock on the room ID for every quote and booking insert; hold expiry checked inside it |
| A booking only moves along allowed status changes; two changes cannot both win | Guarded `UPDATE … WHERE status IN (allowed)` that also raises `version` |
| A payout status is final once set | `UPDATE … WHERE status = 'PENDING'` |

Foreign keys exist only inside one module. References across modules, and between the main database and the shards, are plain IDs (R5) plus copied facts where history matters (R4).

### 3.9 Feature coverage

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

## 4. Architecture

### 4.1 Backend modules

The backend is one Spring Boot 3 / Java 21 application with nine Spring Modulith modules (BE-M01). Each module owns its tables (R2). They follow the SRS feature groups with two exceptions: Auth covers both registration (2.1) and login (2.2), which share the account; and money is split from reservations. Booking owns reservations, cancellations and payout records (2.6). Payment owns the provider's PayPal keys, every PayPal call and the PMS fee (2.6, 2.9), so the provider's keys are read by one module only.

| Module | Owns | Offers other modules | Uses |
|---|---|---|---|
| Auth | Accounts, activation, login, lockout, logout, refresh tokens, Google sign-in; announces "company name changed" | "Who is this token?"; account summary | Email service, Redis: login, Google |
| Profile | Public profile, logo upload; announces "profile changed" | Public profile by provider ID: company name and joined date (from Auth), category, logo | Auth, R2 |
| Property | Cities, branches, rooms, images, amenities, archive, search column and filter copies; announces "room archived"; owns the "rooms in use" hook | Room, branch, city and country lookups; keyword search over rooms | Profile and Payment (calls and events), Auth (events), R2 |
| Discount | Packages, room-to-package links | Active package for a room | Property |
| Booking | Quotes, bookings, availability, approval, cancellation, return payouts, notices, shard routing; implements "rooms in use" | Free rooms for a date range | Property, Profile, Discount, Payment, CP |
| Payment | Provider PayPal keys, PayPal calls, PMS subscription; announces "payment account verified" | Confirm a payment; send a payout; payout status; payee merchant ID; "has verified PayPal keys?" | PayPal |
| Search | No tables. Builds search results for CP. | Nothing (partner API only) | Property, Profile, Discount, Booking |
| Rating | Rating cache, statistics page | Ratings for a list of providers | CP, Redis: cache |
| Event | Event requests and replies on the STOMP connection; top-two ranking | Nothing (partner API only) | Property, Profile, Rating |

**Dependencies point down only.** A module may depend only on modules below it, so a change to a lower module can affect modules above it and never the reverse.

![Backend module dependencies](diagrams/backend-module-dependencies.drawio.png)

Events also only point down: a module listens to announcements from modules below it (Discount to "room archived"; Property to Profile's "profile changed", Auth's "company name changed" and Payment's "payment account verified"). Three places needed care to keep it that way:

- **Property and Discount.** Discount needs Property (does the room exist, whose is it). Property never calls Discount: the website attaches discounts with its own call, and Discount listens for "room archived" to remove its link.
- **Property and Booking.** Booking needs Property (room, country, time zone). Before deleting a room or lowering its quantity, Property must know how many of that room are in use. Property owns a "rooms in use" hook (an interface in Property's exposed package), and Booking implements it: Booking takes the room's lock, counts, and runs Property's change only if allowed (section 3.4). An announcement would not work here: it fires after the change, and the change must be blocked before.
- **Booking and Payment.** Booking asks Payment to confirm payments, send payouts and report their status, and gets each answer back directly. Payment never calls Booking.

**Why Payment is separate from Booking.** Putting PayPal calls inside Booking would make Booking a module that talks to both CP and PayPal. But then the provider's keys would be read by Booking for payouts and by Payment for setup, and two modules would hold a secret. With the split, Payment is the only module that can read the keys or call PayPal, and Booking keeps its rules about which outcome a payment gets.

**Why Search, Event and Rating are modules although they own no tables.** A module is defined by the rules it owns, not by its tables. Each maps to its own SRS feature group (2.5, 2.10, 2.7) and owns rules no other module has: Search the word-matching reading, one-result-per-branch and page filling; Event the top-two ranking and the STOMP exchange; Rating the CP connection, batching and cache, used by both Event and the statistics page. The dependency order also forces them to stand alone. Search needs Booking, so placing it inside Property would make Property call Booking, upward, and recreate a cycle. Rating sits below Event so Event can depend on it, and owns the receptionist's statistics page itself. Merging Search and Event into one module was rejected; they share almost no rules.

A shared kernel holds cross-cutting code only: partner token signing and checking, the outbound HTTP client for CP, and the ShedLock setup. Java interface signatures come with the code in Milestone 2.

### 4.2 How the boundaries are enforced

- **Package visibility.** A module's top package holds only its exposed interfaces and external DTOs; everything else is in `internal`.
- **Checked on every build.** A Spring Modulith `ApplicationModules.verify()` test fails the build if any module uses another module's `internal` package or if the module graph has a cycle (BE-M03/M04).
- **Layers inside a module.** Controller → service → repository, no skipping (BE-M02). Each service is reached through an interface: a controller calls its own module's internal service interface, and other modules call the module's exposed interface (BE-M03/M04). So a controller never depends on a service class, and a service class can change without touching its callers.
- **Two kinds of DTO** (BE-M05/M06). External DTOs carry only what the caller needs; a profile DTO cannot carry the password hash, because that column belongs to Auth's entity, which never leaves Auth.

The build checks Java boundaries, not SQL ones; section 6.1 discusses that gap.

### 4.3 Two API surfaces, authenticated both ways

| Path | Caller | Check |
|---|---|---|
| `/api/v1/...` | PP website (receptionist) | Encrypted access token (JWE, PP-LOGIN-M01; Jones and Hildebrand 2015); its ID is checked against the revocation list in Redis: login on every request |
| `/partner/v1/...` | CP's backend | Partner token signed with CP's private key, valid about one minute, checked with CP's public key; it names the sender, the receiver and what it allows (D21) |

Each path prefix has its own Spring Security filter chain, so a partner token is refused on `/api/v1` and a receptionist's token is refused on `/partner/v1`. In each module the partner controller sits next to the website controller and calls the same services.

PP's calls to CP (RATING-01/02, BOOK-04) carry a partner token signed with **PP's** private key, which CP checks with PP's public key. INT-M03 only asks that nobody but the partner gets in, and a shared secret per direction would meet it. We use signed tokens because both teams agreed them (D21) and because neither team then holds a secret that would let it act as the other. The STOMP connection (section 4.5) is authenticated with CP's partner token when CP connects. PP closes the connection after an hour, and CP reconnects with a fresh token, so a connection never outlives the token check by long.

### 4.4 Shard routing

Only Booking's repository layer (the Shard Router) knows there are two booking databases. An existing record is routed by its ID prefix (`US-` or `CA-`). A new record, such as a quote, is routed by the room's country, which Booking asks Property for. The receptionist's list queries only the shards of the countries where the provider has branches; the customer's list queries both and merges newest first, with the booking ID breaking ties, behind an opaque cursor. Reference data is not sharded.

### 4.5 Event suggestions on one connection

PP-EVENT-M01 requires the top two to reach CP as a real-time socket message. CP holds one STOMP-over-WebSocket connection to PP (STOMP n.d.; Spring n.d.b), authenticated with its partner token. CP sends the event request down that connection, and PP replies on the same connection, only to CP, with the same `requestId`.

This matters because we run two backend instances. CP's connection is attached to one of them. If the request arrived as a separate REST call, it could land on the other instance, which has no way to push to CP's connection; about half the replies would be lost. Asking and answering on the same connection means the instance that receives the request is always the one holding the connection, with nothing to pass between instances. If that instance dies, the connection drops, CP reconnects (to the other instance) and resends with the same `requestId`; the request only reads data, so repeating it is safe.

We rejected relaying replies between instances through Redis (more moving parts for the same result), routing everything to a primary instance (needs our own front server, and breaks again after a failover), and running one instance (gives up the backup stretch goal). This revises D23; our first write-up rejected this option because we thought request–reply needed Socket.IO, but STOMP supports replying to the sender directly. The contract change is proposed to CP as v0.5 (open item 5).

### 4.6 Caching

| Question | Answer |
|---|---|
| What | Each provider's rating summary and statistics, exactly as CP calculated them |
| Where | Redis: cache, separate from Redis: login |
| How | Event asks Rating for a list of providers. Rating reads `rating:` keys, asks CP once (RATING-02) for every provider missing, stores the answers including empty ones, and returns the full set. The statistics page asks Rating for one provider: `rating-stats:` from the cache, or RATING-01 on a miss. |
| How long | 10 minutes |
| Early removal | None; the SRS states rating displays need no real-time updates |
| Not cached | Search results (they depend on dates and live availability, and carry no ratings) and review comments (each page is read once) |

### 4.7 Website structure

The website is a React single-page app built with Vite and deployed separately from the backend.

| Folder | Holds |
|---|---|
| `components/common` | Shared display components |
| `features/<area>/ui` | What the user sees and clicks |
| `features/<area>/hooks` | Behaviour and state; calls services |
| `features/<area>/services` | Calls to `/api/v1` |
| `features/<area>/styles` | The feature's styles |
| `state/` | Login state in a small store; server data through TanStack Query |
| `shared/http` | The HTTP utility: adds the access token, refreshes it in one tab at a time, sends requests |
| `config/` | The API base URL |

Feature folders (auth, profile, property, bookings, discounts, ratings, subscription) mirror the backend modules; a feature uses another feature only through that feature's public parts: its hooks, services and exported components (the property form shows the discounts dropdown and attaches a discount through the discounts service). The website says "property" where the backend says "branch". The rule that matters most: **a UI file never calls the backend**; it calls a hook, and the hook calls a service (FE-L01–L05).

### 4.8 Hosting

PP and CP each run on Render and talk over the internet. DEP-M02 asks us to dockerize the backend, databases, caches and website, so every part of PP is a Docker image we build or pin, run as its own Render service; we do not use Render's managed PostgreSQL or Redis. Render gives each public service an HTTPS address and spreads requests across instances; this router is Render's, so we build and run no front-door server of our own.

| Render service | Count | Note |
|---|---|---|
| PP Backend | 1 web service, 2 instances | Identical and stateless. Render's router removes an instance that fails its health check (Render n.d.a, n.d.c). |
| PP Website | 1 web service | Serves the built website |
| PostgreSQL 16 | 3 private services with disks (Render n.d.b) | Main, booking USA, booking Canada |
| Redis 7 | 2 private services | Login: with a disk, saved, never evicts. Cache: no disk, evicts least-recently-used (Redis n.d.) keys; losing it only means asking CP again. |
| Backup job | 1 cron job | Nightly `pg_dump` (PostgreSQL Global Development Group n.d.c) of the three databases, stored in R2. Needed because self-run databases have no managed backups. |

Images go to Cloudflare R2 (MinIO in development) because instances share no disk. Scheduled jobs (notice retries, payout sending and status checks) take a ShedLock lease so exactly one instance runs each.

The second backend instance, ShedLock, R2 instead of a local disk and answering events on CP's own connection exist only for the backup-backend stretch goal (PP-BOOK-U01). Without that goal, one instance would need none of them. Render services count as the separate machines of DEP-M01 (confirmed 4 December, open item 3): each runs in its own container and reaches the others only over the network.

### 4.9 The six C4 diagrams

All six use C4 notation (Brown n.d.) at a consistent level of detail. Other containers, CP and outside systems are plain boxes with no insides. Every box states its job and technology, and every arrow names its protocol. Colours: PP blue, CP light blue with a dashed border, outside systems grey.

**Which modules get component diagrams (ARCH-D02).** The rubric asks for two modules "whose internal components communicate with each other AND interact with the partner subsystem AND an external system". We read this as the two selected modules together: Booking and Payment call each other, Booking serves CP, and Payment calls PayPal. Each diagram shows the path through the other module as a plain box (CP → Booking → Payment → PayPal). No single module in our design talks to both CP and PayPal directly, and moving PayPal calls into Booking just to satisfy one reading would spread provider keys across modules (section 4.1). The other modules that talk to CP (Search, Rating, Event) call no outside system, and the ones that call outside systems (Auth: email and Google; Payment: PayPal; Profile and Property: R2) do not talk to CP. We have asked the lecturer to confirm the reading (open item 3).

**Figure 1. Backend container diagram** (content: Luong Anh Huy)

![Backend container diagram](diagrams/backend-container.drawio.png)

**Figure 2. Frontend container diagram** (content: Nguyen Dinh Lam)

![Frontend container diagram](diagrams/frontend-container.drawio.png)

**Figure 3. Backend component diagram: Booking** (content: Huynh Quang Dong)

![Backend component diagram: Booking](diagrams/backend-component-booking.drawio.png)

**Figure 4. Backend component diagram: Payment** (content: Nguyen Phan Duc Anh)

![Backend component diagram: Payment](diagrams/backend-component-payment.drawio.png)

**Figure 5. Frontend component diagram: Bookings** (content: Huynh Quang Dong)

![Frontend component diagram: Bookings](diagrams/frontend-component-bookings.drawio.png)

**Figure 6. Frontend component diagram: Property** (content: Nguyen Dinh Song An)

![Frontend component diagram: Property](diagrams/frontend-component-property.drawio.png)

---

## 5. Feature Walk-Throughs

Each slice traces one feature from the click to the last saved row, naming the website part, the backend module, the data store and any partner or outside system, using the names from the diagrams in section 4.9. Each ends with what happens when something goes wrong. Partner error codes come from the contract's error list.

### 5.1 S1: Register, activate and log in

*Content: Luong Anh Huy.*

**Scenario.** A receptionist registers with an email and password, activates the account from the email link, and logs in.

1. The receptionist submits email, phone, country, company name, address and password: **auth UI → hook → service → Auth controller** (`/api/v1`, HTTPS, JSON).
2. **Auth service → repository → Main database.** Every field is checked against the registration rules (section 3.3), the phone is stored in E.164 form, and an email or phone already in use is refused. The account is saved as pending activation with the password hash, the activation token's hash and a 24-hour expiry.
3. **Auth service → Email service.** The receptionist receives the link; only its hash is stored.
4. The receptionist opens the link. Auth hashes the token, checks hash and expiry, marks the account active and clears both activation fields.
5. The receptionist logs in with email or phone and password. Auth first checks **Redis: login** for a lock on the account, then the password hash.
6. A wrong password adds its time to the account's failure set and drops entries older than 60 seconds (email and phone attempts add up). The fifth failure within any 60 seconds locks the account for 15 minutes.
7. On success, Auth returns a 15-minute access token, which the website keeps in memory, and a 7-day refresh token as an `httpOnly` cookie; the refresh token's hash is saved in `refresh_token`.
8. When the access token expires, the website exchanges the refresh token for a new pair; the old refresh token stops working. On logout, Auth adds the access token's ID to the revocation list until it would have expired, and revokes the refresh token.

**Google sign-in (stretch S07).** Auth stores a sign-in state in Redis: login for 10 minutes and sends the browser to **Google**. On return, Auth checks the state, exchanges the code and reads Google's verified email and user ID. A new user completes the missing details before anything is saved; the account is created active with no password. If the email belongs to a password account, sign-in is refused.

**If something goes wrong**

- **Phone number too long.** At step 2 Auth returns `400` naming the phone field. Nothing is saved.
- **Five wrong passwords.** Every attempt is refused while the lock exists; the account unlocks itself after 15 minutes.
- **Redis: login down.** Logins and logged-in requests get `503`; we do not skip the revocation check.

### 5.2 S2: Add and delete a room listing

*Content: Nguyen Dinh Song An.*

**Scenario.** A receptionist adds a room with photos, amenities and a discount package to a branch, and later deletes it. Website parts are from figure 6.

**Add a room**

1. The receptionist opens a branch (**PropertyDetail**), which shows the **RoomListingForm**. Through its hook and services, the form loads the amenity list from **Property** and the provider's packages from **Discount** (Main database).
2. The receptionist fills in the form, picks photos and clicks **Add**: **RoomListingForm → hook → room listing service → Property controller** sends the details and photo files.
3. **Property service → Cloudflare R2.** The backend first checks every field and every photo (type, size), so an invalid form uploads nothing. It then resizes the photos and uploads them. Only the backend can write to R2.
4. **Property service → repository → Main database.** One transaction saves `room_listing` with its search column, the photo keys in `room_image` and the amenities in `room_amenity`.
5. The hook then calls the **discount service → Discount controller**, which saves the chosen package in `room_discount`. If this call fails, the room exists without a discount and the form offers to attach it again.
6. The website shows the new room; its photos load from R2.

**Delete a room**

7. On a **RoomListingCard** the receptionist clicks **Delete**: **hook → room listing service → Property controller**.
8. **Property calls its "rooms in use" hook; Booking takes the room's lock** in the booking database of the branch's country and counts the most rooms of this type taken on any one night from today on, by pending or confirmed bookings and live holds.
9. The count is 0, so, still under that lock, Property's change runs: one transaction copies the room to `archived_room_listing` (amenities and photo keys as lists) and removes it from `room_listing`, `room_image` and `room_amenity`. It commits, and Booking releases the lock. Property then announces "room archived", and **Discount** removes the row in `room_discount`; with no foreign key across modules, nothing blocks the delete. Search no longer finds the room.

A quote or booking for this room waits for the lock, then reads the room as archived and is refused, so nothing can be sold between the count and the delete. Lowering a room's quantity follows the same path.

**If something goes wrong**

- **Invalid form** (quantity 0, missing name). At step 3 Property returns `400` with an error per field before uploading anything; the form shows each under its field and nothing is saved.
- **The room is still in use.** At step 8 the count is above 0; Property returns `409` and the receptionist must deal with those bookings first.
- **Photos uploaded but the save fails.** At step 4 the transaction rolls back; Property deletes the files it just uploaded, so R2 keeps no orphan photos.

### 5.3 S3: Search, then the event top two

*Content: Nguyen Dinh Lam.*

**Scenario.** A customer searches CP for a hotel with Free WiFi in Toronto, 10 to 12 March 2027. Later a Premium customer favourites a Toronto event, and PP suggests the two best-rated providers in that city. Search, Rating and Event have no component diagram, so inside each module the trace follows controller → service → repository.

**Search**

1. **CP → PP, SEARCH-01** (`POST /partner/v1/providers/search`, partner token): city Toronto, country CA, keyword "wifi", type `HOTEL`, amenity `FREE_WIFI`, the dates, limit 20.
2. **Render** passes the request to one instance. The partner filter chain checks the token; the **Search** partner controller checks dates and page size.
3. **Search → Property → Main database.** Reads candidate Toronto hotels whose search column matches "wifi" and that have Free WiFi, from providers that can take bookings, one per branch, in the fixed order (best match, then lowest price, then branch ID), a batch at a time. Category and "can take bookings" are copies on the room row, so this is one indexed query. Provider name and logo come from **Profile**. Nothing is written.
4. **Search → Booking → Booking database: Canada.** Counts free rooms for each candidate by the busiest night. Branches with no free room are dropped and the next batch is read until there are 20.
5. Search returns 20 results (name, type, city, logo, starting price, amenities, free rooms) and a `nextCursor` marking where reading stopped. CP adds each provider's rating from its own data and shows the list; scrolling sends the cursor back. Search made no call to CP.

**Event top two**

6. CP holds a STOMP connection to PP, authenticated with its partner token. A Premium customer favourites "Toronto Winter Festival"; **CP sends EVENT-01 down that connection** with the city, the dates and a `requestId`.
7. The instance holding the connection receives it. **Event → Property, Profile → Main database**: branches in the city matched by country and name, ignoring case and accents (so "Montreal" finds "Montréal"), only providers that can take bookings (the same copy Search uses), each branch's cheapest room, and each provider's name and joined date. **Event → Rating → Redis: cache**: their ratings; one cached 4 minutes ago is used as is.
8. For providers not in the cache, **PP → CP, RATING-02**: one batch call. Rating stores each answer for 10 minutes, including providers with no reviews.
9. Event ranks providers by rating, then number of reviews, then who joined PP first (D24); providers with no reviews come last. It keeps up to two, one branch each, and **replies on the same connection** (EVENT-02) with the same `requestId`. CP shows the suggestion to customers who favourited the event.

**Last thing saved:** the rating cache entries at step 8. S3 writes no PostgreSQL rows.

**If something goes wrong**

- **Check-out before check-in.** At step 2 the controller returns `400 VALIDATION_FAILED` naming the check-out field, before any database is read.
- **CP is down and a rating is not cached.** Search is unaffected. At step 8 Event cannot fetch that rating and ranks the provider last, as if it had no reviews (open item 7).
- **The instance holding the connection dies.** CP reconnects (to the other instance) and resends EVENT-01 with the same `requestId`.

### 5.4 S4: Quote, pay, book and approve

*Content: Huynh Quang Dong.*

**Scenario.** A Premium customer books one room in New York for 10 to 12 December 2026, two adults. Two nights at $120 with 10% off is **$216**. Backend parts are from figure 3; website parts from figure 5.

1. **Quote. CP → PP, BOOK-00** (`POST /partner/v1/bookings/quote`): customer, membership, room, dates, guests. The **Booking Partner Controller** checks rooms ≤ adults + children and passes it to **Quote and Hold**.
2. **Read the price.** Through their interfaces: **Property** (room, branch, city, country), **Discount** (the room's package), **Payment** (the provider's merchant ID, which CP's checkout pays).
3. **Hold the room.** **Quote and Hold → Repository → Shard Router → Booking database: USA.** Under the room's advisory lock: read the room's quantity (it is not archived), count rooms taken on the busiest night, then save a quote with the locked $216 and a 15-minute expiry. CP receives the `US-` quote ID, the total and the merchant ID to pay.
4. **Pay. CP → PayPal.** CP creates the PayPal order with the quote ID as its `custom_id`; the checkout takes exactly $216 from the customer into the provider's account, and CP receives a payment reference.
5. **Book. CP → PP, BOOK-01**: quote ID, CP's request ID, payment reference, contact details. It may reach the other instance; both share the same databases.
6. **Same request ID?** No booking has this request ID, so continue.
7. **Confirm the payment.** **Booking Service → Payment → PayPal**, before any lock. The payment is captured to this provider and its `custom_id` is this quote. The payer's PayPal account ID is kept.
8. **Create the booking.** Booking takes the room's lock. Inside it: no booking or payout exists for this payment, the quote is unused, amount and currency match it, and the hold is still live. So in one transaction the quote is marked used and the booking saved as pending (version 1), with the payer's account ID. CP shows "Awaiting provider approval". If CP's reply is lost and CP resends, step 6 returns the same booking.
9. **Approve.** **BookingsPage → useBookingLists → booking service → Booking Website Controller** reads the pending list, newest first, from the USA shard only (this provider has no Canadian branches). In **BookingActions** the receptionist clicks **Approve**: one guarded update moves the booking from pending to confirmed (version 2) and saves a "booking confirmed" notice in the same transaction.
10. **Tell CP. PP → CP, BOOK-04.** Right after the commit, the **Notice Sender** posts the notice with the full booking and its version. CP accepts it and updates its copy. **Last saved row:** the notice's sent time. Had CP been down, **Booking Jobs** (holding its ShedLock lease) would retry it.

**If something goes wrong**

- **No room free.** At step 3 the count finds none: `409 ROOM_NOT_AVAILABLE`, no hold, no money moved.
- **Different details under an old request ID.** At step 6: `409 DUPLICATE_REQUEST_CONFLICT`, no second booking.
- **Hold expired and the room was taken meanwhile.** At step 8, inside the lock, the hold has expired, so Booking recounts and finds no room. It saves a return payout for the full $216, with the reply code, instead of a booking and replies `409 ROOM_NOT_AVAILABLE` with the payout reference. A retried request finds that payout for the same payment inside the lock at step 8 and gets the same answer; no second payout is created.
- **A payment for another quote.** At step 7 the `custom_id` names a different quote: `422 PAYMENT_NOT_VERIFIED`, no payout. The payment still belongs to its own quote, so CP must send BOOK-01 for that quote.
- **The amount differs from the quote.** At step 8 the captured amount is not $216. The money is in the provider's account, so PP saves a return payout for the captured amount and replies `422 PAYMENT_AMOUNT_MISMATCH`.
- **The customer cancels while the receptionist approves.** Both updates are guarded; whichever commits first wins. If the cancellation wins, the approval changes no row and the website gets `409` and reloads the list.

### 5.5 S5: Cancel and return the money

*Content: Nguyen Phan Duc Anh.*

**Scenario.** On 5 December a customer cancels the $216 New York booking from section 5.4, which checks in on 10 December. Parts are from figures 3 and 4.

1. **Cancel. CP → PP, BOOK-03** (`POST /partner/v1/bookings/{id}/cancellation-requests`) with CP's request ID. The **Booking Partner Controller** checks the partner token and that this customer owns the booking, then calls **Cancellation**.
2. **Find the booking.** The **Shard Router** reads `US-` and opens **Booking database: USA**.
3. **Same request ID?** The booking holds no cancel request ID yet, so continue. (A retry with the same ID and content gets the recorded result; the same ID with different content gets `409 DUPLICATE_REQUEST_CONFLICT`.) **Check the rule** (D06). A customer may cancel until the day before check-in, in the property's local calendar; Booking asks Property for the time zone. 5 December is early enough.
4. **Save three things in one transaction.** A guarded update moves the booking from confirmed to cancelled by the customer and stores CP's cancel request ID (version 3); return payout attempt 1 is saved as pending for the full $216 to the payer's account, not yet sent; a "booking cancelled" notice is saved. The room is free again at once. CP receives `200` with payout status pending.
5. **Tell CP.** Right after the commit, the **Notice Sender** delivers the "booking cancelled" notice (BOOK-04), so CP can tell the customer within a second.
6. **Send the money.** The **Payout Sender** job picks up the unsent payout and calls **Payment → PayPal Payouts** with the provider's keys: $216 from the provider's account to the payer, with our payout ID as the batch ID and the `PayPal-Request-Id`. PayPal's batch ID is saved. This is a new payment, not a refund of the original (PP-MONEY-M02).
7. **Check the result.** On its next run the Payout Sender asks Payment for the payout's status. PayPal reports success, so in one transaction the payout becomes succeeded (only if still pending), the booking's version rises to 4, and a "payout updated" notice with the full booking and its payout is saved.
8. **Tell CP again.** The Notice Sender delivers it; CP shows the money as returned. **Last saved row:** that notice's sent time.

**The receptionist can cancel too.** In **BookingActions** the receptionist clicks **Cancel**, or **Decline** on a pending booking. The **Booking Website Controller** calls the same **Cancellation** service: decline is a cancellation by the receptionist before approval, and the customer has already paid, so it also returns the money. The receptionist may cancel a confirmed booking any time before check-in, and may decline a pending booking at any time, even after its check-in date, so a booking nobody approved never keeps the customer's money. The booking records that the receptionist cancelled. From step 4 the trace is the same.

**If something goes wrong**

- **Too late.** On 10 December, the check-in day, the rule fails at step 3: `422 BOOKING_NOT_CANCELLABLE`. Nothing is saved and no money moves.
- **The instance crashes during step 6.** The payout has no PayPal batch ID saved yet. The next job run sends it again with the same request ID; PayPal does not pay twice and returns the original batch ID, so step 7 can still check it. If PayPal rejects the repeat as a duplicate instead, the payout is marked sent and flagged for the team.
- **PayPal rejects the payout.** At step 7 the payout becomes failed with PayPal's reason, which reaches CP in the notice. The receptionist can press **Retry payout** in **BookingActions**, which goes to Cancellation and creates attempt 2; attempt 1 and its reason are kept. A payment returned with no booking is retried the same way from the Cancelled list.
- **CP is down.** Notices stay saved and are retried with growing gaps, up to every 10 minutes, until CP accepts them; the team is alerted after 10 failures.

---

## 6. Quality Attributes

For each quality we give two advantages and two limitations of our design. These are design-level arguments, not measurements.

### 6.1 Maintainability

*Content: Nguyen Dinh Song An.*

**Advantage: module boundaries the build enforces.** Because every module exposes only an interface, dependencies point down only, and the Modulith test fails the build on any violation, a developer changing Discount's internals cannot break Booking without the build noticing. Each module can be tested alone, and the impact of a change can be read from the dependency figure: changing Property may affect the modules above it, while changing Search affects nothing below.

**Advantage: the website is layered.** Every feature has separate UI, hook and service layers, and no UI file calls the backend. When clicking a property card does not open its details but the card renders correctly, the fault is in the hook that loads the details, so there is one place to look.

**Limitation: one application is deployed as one piece.** A change to any module means redeploying the whole backend, and a fault in one module, such as a memory leak in Event, can stop bookings too. We accept this because one deployable is far simpler for a five-person team to build, test and run than separate services. To reduce the risk we restart the two instances one at a time so updates cause no downtime, run module tests before every deploy, and rely on the enforced boundaries to move a troublesome module into its own service later if needed.

**Limitation: the build checks Java boundaries, not database ones.** The Modulith test stops one module calling another's internal classes, but nothing stops a developer writing SQL that reads another module's table, which would quietly recreate the coupling. We accept this to keep one main database simple to run. To close the gap we would give each module its own PostgreSQL schema and login, so the database itself refuses cross-module reads.

### 6.2 Extensibility

*Content: Nguyen Dinh Song An.*

**Advantage: every backend module has the same shape.** A new feature group, such as loyalty points, becomes a new module with the same controller, service, repository and DTO layers. The build test stops it reaching into other modules' internals, and the one-way dependency rule tells the developer where it may sit.

**Advantage: fixed lists are data.** Adding a "dishwasher" amenity is one row in `amenity` and one new code in the API contract; no table changes. Amenities, countries and cities are all lookup tables (R7).

**Limitation: discounts are percentages only.** A provider who wants "$20 off" cannot set it up. We accept this because the SRS lets us choose the rule and one rule is simpler to build and test. Supporting it means a type and amount on `discount_package`, a second calculation in quotes, and a contract update.

**Limitation: a new country needs a new booking database.** Serving Mexico would need a third shard, an `MX-` prefix, and customer lists that ask three databases. We accept this because the project serves two countries and country routing stays simple; to reduce the work we would move the country-to-database map into configuration.

### 6.3 Resilience

*Content: Nguyen Phan Duc Anh.*

**Advantage: no notice or payout is lost to a crash or an outage.** A receptionist approves a booking while CP is restarting: the booking is confirmed, the notice was saved in the same transaction, and the sender keeps retrying until CP is back. If CP sees a notice twice or out of order, it keeps the highest version of the booking or payout. Payouts follow the same pattern: saved with the cancellation, sent by a job, and tagged so PayPal never pays twice after a retry. The alternative, calling CP or PayPal straight after saving, loses the message whenever the instance dies between the two steps.

**Advantage: one backend instance can fail without stopping bookings.** If one instance crashes mid-day, Render's health check removes it and sends all requests to the other. Receptionists stay logged in because sessions live in Redis and PostgreSQL, not memory; the scheduled jobs' ShedLock leases expire and the surviving instance takes them over; CP's STOMP connection reconnects to the surviving instance.

**Limitation: one main database and one login Redis.** If the main database stops, nobody can manage rooms, search or get a quote; existing bookings are safe in the shards, but almost no new work can start. If Redis: login stops, every website request gets `503`, because PP will not skip the revocation check. We accept both because each is small and shared by every request, and replicated copies add cost and operations beyond Medium. We take nightly database backups now. The next steps would be a standby database that can take over and a Redis replica with automatic failover.

**Limitation: event ranking depends on CP.** Search needs nothing from CP. But if CP is down for more than 10 minutes, providers whose cached rating has expired cannot be ranked fairly in the event top two, and the receptionist's statistics page cannot load. We accept this because CP owns ratings and PP must not keep its own copy (PP-RATING-S01). To reduce it, Rating could keep serving the last value past its expiry while CP is unreachable, marked as possibly out of date.

### 6.4 Scalability

*Content: Huynh Quang Dong.*

**Advantage: booking work is split by country.** Every quote, booking and cancellation for a US room runs on the USA shard and every Canadian one on the Canada shard, so each database carries only its country's writes, storage and connections, and each can be sized on its own. A receptionist whose branches are all in one country reads only that country's shard, and an outage of one country's database does not stop bookings in the other.

**Advantage: backend instances can be added.** No instance holds anything in memory between requests, so Render can spread quotes and searches over more instances when demand grows. The event connection is unaffected because each request is answered by the instance holding CP's connection.

**Limitation: the US shard will be busier.** Splitting by country does not balance load: if US bookings grow much faster, the USA database takes most of the work while the Canada database has spare capacity. We accept this because routing by country needs no lookup and a new country needs no data movement. We would first give the busy database more resources, and later split that country further, which needs a data migration and a new routing rule.

**Limitation: the main database limits reads.** Every search and quote reads rooms and branches from the one main database, so adding backend instances stops helping once it is busy. We accept this because one store keeps reference data simple at this size. We would first tune queries and indexes, then add a read-only copy for reads that can be slightly out of date.

### 6.5 Security

*Content: Luong Anh Huy.*

**Advantage: logouts and lockouts cannot be undone by accident.** When a receptionist logs out, the access token's ID goes on the revocation list in the dedicated Redis: login until the token would have expired, so a replayed token is refused. That Redis saves to disk and never evicts keys, and it is separate from the cache, so clearing ratings can never undo a logout or a lockout. If it is unreachable, PP refuses logins rather than skipping the check.

**Advantage: each caller has its own door and its own proof.** A stolen receptionist token sent to `/partner/v1/bookings/quote` is refused, because that path accepts only partner tokens signed with CP's private key. Partner tokens last about a minute and name sender, receiver and permissions, and PP signs its own calls to CP the same way, so neither team holds the other's secret.

**Limitation: PP holds providers' PayPal keys.** To send return payouts from the provider's own account (PP-MONEY-M02), PP stores each provider's sandbox app keys; a breach of PP could expose them. We accept this because it is the only way to meet M02 without PayPal partner approval. The keys are encrypted, never returned by any API, and readable only by the Payment module; in production, PayPal's partner programme would replace them with revocable permission tokens.

**Limitation: PP trusts CP's word on membership.** A bug in CP, or a stolen CP key, could send the wrong membership with a quote and earn a customer a discount they are not entitled to. We accept this because CP owns memberships and the separate membership check was removed by agreement (D25); checking every quote with CP would add a call to every booking. CP enforces membership on its side, and each quote records the membership used, so wrong discounts can be traced.

### 6.6 Performance

*Content: Nguyen Dinh Lam.*

**Advantage: search never calls CP.** Search reads only PP's own databases; CP adds ratings from its own data. A search is never slowed by a call across the internet, and a slow CP cannot slow PP's search. Event ranking, which does need ratings, fetches every missing one in a single RATING-02 call and keeps them for 10 minutes, so a busy event city costs one call to CP per 10 minutes, not one per request.

**Advantage: one indexed search column and filled pages.** "Single Bed Free WiFi Homestay" is one indexed full-text lookup on `search_text` rather than text matching across five tables. Results come 20 at a time in a fixed order, and the cursor continues from where reading stopped, so later pages cost no more than the first.

**Limitation: event ranking can use ratings up to 10 minutes old.** A review posted in CP does not change the event top two until the cache entry expires. We accept this because the SRS states rating displays need no real-time updates, and it saves a call to CP on every event request. A shorter expiry, or CP telling us when a rating changes, would reduce it.

**Limitation: free rooms are counted on every search, in a second database.** Each batch of candidates is read from the main database and then counted in the booking shard, two round trips with no join, and when most branches are full Search may read several batches to fill one page. We accept this because the count is always correct and a stored availability table would duplicate the bookings. Caching results per city and date range for one minute, cleared when a room or booking in that city changes, would reduce it.

---

## 7. Partner Integration Summary

PP and CP share one API contract in the `api-contract` repository (Squad Unicorn 2026). Version 0.4, published 2 December 2026, contains all of PP's earlier decisions. The changes from this review are in v0.5, agreed with CP on 4 December (open item 5), and marked below. All REST paths are under `/partner/v1`, over HTTPS, with partner tokens.

| ID | Endpoint | Caller → owner | What it does | What we decided |
|---|---|---|---|---|
| SEARCH-01 | `POST /providers/search` | CP → PP | Search with filters | One result per branch; 20 per page (max 50) with a cursor; only branches with a free room when dates are given; codes, not display text; no ratings or comments (lecturer, 30 Nov). *v0.5: `overallRating` and `reviewCount` removed; CP adds them. The shared `ProviderSummary` type is split, so EVENT-02 keeps them. Room name joins the full-text fields.* |
| SEARCH-02 | `GET /branches/{branchId}/rooms` | CP → PP | Rooms of the chosen branch | The path names what it takes |
| SEARCH-03 | `GET /rooms/{roomId}` | CP → PP | One room's details | As CP proposed |
| BOOK-00 | `POST /bookings/quote` | CP → PP | Quote and 15-minute hold | CP sends the membership; PP locks price and discount |
| BOOK-01 | `POST /bookings` | CP → PP | Create a booking after payment | Same request ID returns the same outcome; different content → `409`; one booking or one return payout per payment. *v0.5: `payoutEmail` removed from the request and from the shared booking format (BOOK-01 to 05), the payer comes from PayPal; CP puts the quote ID in the PayPal order's `custom_id` (a different quote → `422 PAYMENT_NOT_VERIFIED`); after a timeout CP resends with the same request ID until it gets an answer.* |
| BOOK-02 | `GET /bookings/{bookingId}` | CP → PP | One booking | One shared booking format |
| BOOK-03 | `POST /bookings/{bookingId}/cancellation-requests` | CP → PP | Cancel | Full return; customer until the day before check-in; who cancelled is recorded; same request ID returns the recorded result |
| BOOK-04 | `POST /booking-outcomes` | PP → CP | Booking and payout notices | Full booking snapshot with its payout; a payout with no booking as `returnPayout`; first sent right after the change commits; CP ignores repeats. *v0.5: a `version` field replaces `updatedAt` for ordering (the booking's, or a booking-less payout's own); CP keeps the highest. Retries continue with no limit, gaps capped at 10 minutes, instead of stopping after 10 tries.* |
| BOOK-05 | `GET /customers/{customerId}/bookings` | CP → PP | A customer's bookings | Also used to check who may review |
| RATING-01 | `GET /providers/{providerId}/ratings` | PP → CP | Statistics and comments page | Each preset option's percentage is out of that option's star group (D16) |
| RATING-02 | `POST /rating-summaries/batch` | PP → CP | Ratings for many providers, to rank event suggestions | Cached by PP for 10 minutes |
| EVENT-01 | STOMP send on the event connection *(v0.5: was a REST POST)* | CP → PP | Ask for event suggestions | Sent on the connection PP replies on. *v0.5: CP creates the `requestId` and reuses it when it resends after a reconnect (v0.4: PP created it); PP closes the connection hourly and CP reconnects with a fresh token (v0.4: the connection outlived the token).* |
| EVENT-02 | STOMP reply to CP's own queue *(v0.5: was the broadcast topic `event.recommendations`)* | PP → CP | The top two | Same `requestId`; ranked by rating, then reviews, then who joined first; each suggestion keeps `overallRating` and `reviewCount`, which PP-EVENT-S02 requires. |
| REVIEW-01, MEMBER-01, DISCOUNT-01 | | | | Unused since v0.4: BOOK-05 answers review checks, CP sends membership with the quote, the quote carries the discount. *v0.5: DISCOUNT-01's leftover row in the overview table removed.* |

**Across all endpoints:** USA and Canada in US dollars instead of Vietnam and dong; codes for every fixed list; one shared error format and paging limit; check-in and check-out are the property's local dates.

**Outside the partner contract:** PayPal (payment confirmation, payouts, payout status, PMS), Google sign-in, activation emails.

---

## 8. Stretch Goals

| ID | What | What it changes in the design |
|---|---|---|
| S02 | Teamwork at the highest level | No design change. Every task has a definition-of-done checklist. |
| S03 | A JSON example for every endpoint | No design change. The examples are in the contract and feed the fake CP used in development. |
| S04 | Backup booking backend (PP-BOOK-U01) | Two stateless instances behind Render's router; ShedLock so each scheduled job runs once; images in R2; event requests answered on CP's own connection so either instance can hold it. Evidence: stop one instance and show bookings from the website and CP still succeed. |
| S06 | Refresh tokens (PP-LOGIN-U02) | `refresh_token` table; 15-minute access and 7-day refresh tokens; each refresh token works once; the website refreshes in one tab at a time. |
| S07 | Google sign-in (PP-LOGIN-U01, PP-REG-U01/U02) | Sign-in method and Google ID on the account; password optional; details completed before the account is created. |

**Dropped:** S08 (PayPal webhook for payout results): payouts are sent from each provider's own PayPal app, so a webhook would need registering in every provider's app; the payout job's status checks meet PP-MONEY-M03 instead. S09 (live booking updates on the receptionist's screen): not a Medium requirement, and it would bring back the problem of pushing to a connection held by the other instance.

**Not taken:** headless UI components (S05), and items ruled out entirely: Kafka, microservices, separate machines for every part, escrow payments, split account databases and PMS sharing with another squad.

---

## 9. Open Items

| # | Item | What it affects | Who decides |
|---|---|---|---|
| 1 | Closed 30 November: the lecturer confirmed search results need no ratings or comments from PP. Event suggestions keep their ratings (PP-EVENT-S02). | SEARCH-01 (contract v0.5) | Settled |
| 2 | The rating percentage rule was agreed on 28 November; CP's written confirmation in the contract is still to come. | RATING-01, statistics page | CP |
| 3 | Render services as the machines of DEP-M01: closed 4 December, accepted. Still open: whether our reading of ARCH-D02 (the two modules together reach CP and PayPal) is accepted | Sections 4.8, 4.9 | Lecturer |
| 4 | Closed: PP-PMS-S02 (PMS access for a partner squad) is an Ultimo requirement (SRS 2.9.3); 2.9.2 defines no extra Medium feature. If it is ever needed, one "subscription active?" check in Payment gates it. | `pms_subscription` | Settled |
| 5 | Contract v0.5: EVENT-01 sent on the STOMP connection and EVENT-02 replied to CP's own queue; CP creates the event `requestId` and reuses it on resend; PP closes the connection hourly; `payoutEmail` removed from BOOK-01 and the shared booking format; quote ID in the PayPal order's `custom_id`; CP resends BOOK-01 with the same request ID after a timeout; `version` in BOOK-04 replaces `updatedAt` (and in `returnPayout` for a payout with no booking); notices retried with no limit (gaps capped at 10 minutes); ratings removed from SEARCH-01 (`ProviderSummary` split so EVENT-02 keeps them); room name added to the full-text fields; DISCOUNT-01's leftover overview row removed | Sections 3.6, 3.7, 4.5, 7 | Closed: agreed with CP 4 December |
| 6 | Sandbox checks: how to read a provider's verified merchant ID from their keys; that PP can read a payment created by CP's checkout; that Payouts honours `PayPal-Request-Id` (if it rejects the repeat instead, PP marks the payout sent and flags it) | Sections 3.7, 5.4, 5.5 | S5, Milestone 2 |
| 7 | How to rank the event top two when CP is down and no ratings are cached | Section 6.3 | Team and CP |
| 8 | Closed 4 December: the profile row is created on first save; access token in memory, refresh token in an `httpOnly` cookie | Section 3.3 | Settled |
| 9 | Our reading of PP-SEARCH-M01's "OR semantics": each word may match any field, every word must match | Section 3.5 | Lecturer |

---

## 10. References

The references follow RMIT Harvard (RMIT University Library n.d.); the AI acknowledgement follows the RMIT Library AI guidelines. Requirement IDs in this report come from the three course specifications.

<div class="refs">

- Anthropic (2026) *Claude* [Large language model], accessed 4 December 2026. <https://claude.ai/>
- Brown S (n.d.) *The C4 model for visualising software architecture*, C4 model website, accessed 4 December 2026. <https://c4model.com/>
- Cloudflare (n.d.) *Cloudflare R2*, Cloudflare Docs website, accessed 4 December 2026. <https://developers.cloudflare.com/r2/>
- Jones M and Hildebrand J (2015) *JSON Web Encryption (JWE)*, RFC 7516, RFC Editor website, accessed 4 December 2026. <https://www.rfc-editor.org/rfc/rfc7516>
- Krecan L (n.d.) *ShedLock: distributed lock for your scheduled tasks*, GitHub website, accessed 4 December 2026. <https://github.com/lukas-krecan/ShedLock>
- Mozilla (n.d.a) *Set-Cookie header*, MDN Web Docs website, accessed 4 December 2026. <https://developer.mozilla.org/en-US/docs/Web/HTTP/Headers/Set-Cookie>
- Mozilla (n.d.b) *Web Locks API*, MDN Web Docs website, accessed 4 December 2026. <https://developer.mozilla.org/en-US/docs/Web/API/Web_Locks_API>
- PayPal (n.d.a) *Idempotency*, PayPal Developer website, accessed 4 December 2026. <https://developer.paypal.com/api/rest/reference/idempotency/>
- PayPal (n.d.b) *Orders v2*, PayPal Developer website, accessed 4 December 2026. <https://developer.paypal.com/docs/api/orders/v2/>
- PayPal (n.d.c) *Payouts v1*, PayPal Developer website, accessed 4 December 2026. <https://developer.paypal.com/docs/api/payments.payouts-batch/v1/>
- PostgreSQL Global Development Group (n.d.a) *Explicit locking*, PostgreSQL 16 documentation, PostgreSQL website, accessed 4 December 2026. <https://www.postgresql.org/docs/16/explicit-locking.html>
- PostgreSQL Global Development Group (n.d.b) *Full text search*, PostgreSQL 16 documentation, PostgreSQL website, accessed 4 December 2026. <https://www.postgresql.org/docs/16/textsearch.html>
- PostgreSQL Global Development Group (n.d.c) *pg_dump*, PostgreSQL 16 documentation, PostgreSQL website, accessed 4 December 2026. <https://www.postgresql.org/docs/16/app-pgdump.html>
- Redis (n.d.) *Key eviction*, Redis website, accessed 4 December 2026. <https://redis.io/docs/latest/develop/reference/eviction/>
- Render (n.d.a) *Health checks*, Render website, accessed 4 December 2026. <https://render.com/docs/health-checks>
- Render (n.d.b) *Private services*, Render website, accessed 4 December 2026. <https://render.com/docs/private-services>
- Render (n.d.c) *Scaling Render services*, Render website, accessed 4 December 2026. <https://render.com/docs/scaling>
- RMIT University (2026a) 'RoomScanner System: Common Technical Requirements Specification' [course material, ISYS3461, version 1.0], RMIT University, Ho Chi Minh City.
- RMIT University (2026b) 'RoomScanner System: Customer Portal Software Requirements Specification' [course material, ISYS3461, version 1.0], RMIT University, Ho Chi Minh City.
- RMIT University (2026c) 'RoomScanner System: Provider Portal Software Requirements Specification' [course material, ISYS3461, version 1.0], RMIT University, Ho Chi Minh City.
- RMIT University Library (n.d.) *RMIT Harvard style guide*, Easy Cite referencing guide, RMIT University Library website, accessed 4 December 2026. <https://www.lib.rmit.edu.au/easy-cite/?styleguide=styleguide-1>
- RMIT University Library (2026) *Artificial intelligence (AI): acknowledgement and referencing guidelines*, RMIT University Library website, accessed 4 December 2026. <https://rmit.libguides.com/referencing_AI_tools/introduction>
- Spring (n.d.a) *Spring Modulith*, Spring website, accessed 4 December 2026. <https://docs.spring.io/spring-modulith/reference/>
- Spring (n.d.b) *STOMP*, Spring Framework reference documentation, Spring website, accessed 4 December 2026. <https://docs.spring.io/spring-framework/reference/web/websocket/stomp.html>
- Squad Unicorn (2026) *api-contract* [GitHub repository, version 0.5], GitHub website, accessed 4 December 2026. <https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/api-contract>
- STOMP (n.d.) *STOMP Protocol Specification, Version 1.2*, STOMP website, accessed 4 December 2026. <https://stomp.github.io/stomp-specification-1.2.html>

</div>

## 11. Appendix: Requirement Map

| Requirement | What it asks | Where it is answered |
|---|---|---|
| M1-D01 | Design report, complete data model, C4 diagrams; explain entities, relationships and coverage | This report; section 3; section 4.9; `entities-rationale.md` |
| M1-D02 | Project Charter, API contract, task records, stand-up minutes, sprint review, contribution declaration | Outside this report: the project board, the `api-contract` repository, stand-up minutes (issues #42 and #82), the sprint review and contribution declaration (#48), and the Project Charter submitted with the milestone files |
| M1-P01 | The data model supports the required features | Section 3.9 |
| M1-P02 | Trace feature workflows through layers, modules, stores, partner and outside systems | Section 5 |
| M1-P03 | Two advantages and two limitations for six qualities | Section 6 |
| M1-P04 | Clear, consistent presentation | This report and its diagrams |
| ARCH-D01 | One backend and one frontend container diagram | Section 4.9, figures 1–2 |
| ARCH-D02 | Two backend component diagrams with partner and outside paths | Section 4.9, figures 3–4, and our reading of the requirement |
| ARCH-D03 | Two frontend component diagrams | Section 4.9, figures 5–6 |
| ARCH-D04–D06 | Consistent detail; responsibilities, technology and channels; diagrams match the architecture | Sections 4.1, 4.7, 4.9 and 7 |
| BE-M01 | Modular monolith with bounded contexts | Section 4.1 |
| BE-M02 | Layer access rule | Section 4.2 |
| BE-M03, BE-M04 | Internal and external interfaces | Sections 4.1 and 4.2 |
| BE-M05, BE-M06 | DTOs; internal and external kept apart | Section 4.2 |
| BE-M07 | Shard the primary resource; query only relevant shards | Sections 3.2 and 4.4 |
| BE-M08 | Redis caching with stated expiry | Sections 3.5 and 4.6 |
| FE-L01–L05, FE-M01–M03 | Website layers, shared components, feature folders | Section 4.7 |
| DEP-M01, DEP-M02 | Several machines; everything in Docker | Section 4.8 |
| INT-M01 | Use the real partner's data over REST | Sections 4.6 and 7 |
| INT-M02 | Give the partner what it needs | Section 7 |
| INT-M03 | Only the trusted partner may call | Section 4.3 |

**PP SRS Medium requirements**

| Requirement | Where it is answered |
|---|---|
| PP-REG-M01–M03 | Section 3.3 (registration rules) |
| PP-LOGIN-M01 | Section 4.3 (JWE access token) |
| PP-LOGIN-M02 | Section 3.3 (lockout policy) |
| PP-LOGIN-M03, PP-LOGIN-M04 | Section 3.3 (Redis: login), section 6.5 |
| PP-PROFILE-M01 | Section 3.3 (logo size) |
| PP-ROOM-M01 | Section 3.4 (fixed amenity list) |
| PP-ROOM-M02 | Section 3.6 (workflow lists and archive) |
| PP-SEARCH-M01 | Section 3.5 (how words and filters combine) |
| PP-SEARCH-M02 | Section 3.5 (paging) |
| PP-MONEY-M01 | Sections 3.6 and 5.4 (BOOK-01, approval) |
| PP-MONEY-M02, PP-MONEY-M03 | Sections 3.7 and 5.5 |
| PP-RATING-M01 | Section 3.5 (rating cache, statistics page) |
| PP-EVENT-M01 | Section 4.5 |

Simplex (S) requirements are traced field by field in `entities-rationale.md` sections 4, 5 and 8.

**Source documents:** `entities-rationale.md` (every table and field) · `decisions.md` (D01–D31) · `entities-architecture.md` · `stretch-goals.md` · `CommonRequirements_v1.0` · `ProviderPortalSRS_v1.0`.
