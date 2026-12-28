# Provider Portal: Entities and Architecture Brainstorm

**Team:** Provider Portal (PP)
**Target level:** Medium (modular backend, modular frontend components, multiple machines, Docker)
**Prepared:** 22 Nov 2026
**Status:** Brainstorm record. The entity list in Part 1 is **replaced by [entities-rationale.md](entities-rationale.md)**, which is the source of truth for the data model. Parts 2 and 3 remain the reasoning behind E01–E11 and A01–A19.

This doc covers how we store our data and how we build the system. For decisions we must agree with CP (payments, contract, search rules), see [decisions.md](decisions.md).

Each item has three parts:

- **What we're deciding:** the question in plain words.
- **Requirement source:** the requirement ID, document and page, with a close paraphrase. Check the PDF for exact wording.
- **Options:** each one's good and bad points.
- **Recommendation:** our suggested choice.

**Short names used:**

| Name | Meaning |
|---|---|
| Entity | A type of thing we store, e.g. Branch, Room, Booking. Usually one database table. |
| Module | One self-contained part of the backend that owns one business area, e.g. Booking |
| Shard | A separate database holding part of the data. Medium requires splitting bookings this way (BE-M07). |
| Cache | A short-lived copy of data kept to avoid repeating slow work (BE-M08) |

---

## Part 1: Starting Entity List

A first draft to argue about. Items marked * are explained in the decisions below.

**Diagram:** [diagrams/entities-erd.drawio](diagrams/entities-erd.drawio) (open in draw.io to edit). Preview:

![Entity diagram draft](diagrams/entities-erd.drawio.png)

| Entity | What it holds | Key fields | Where it lives |
|---|---|---|---|
| **ProviderAccount** | Login identity, one per provider | email, phone (code + number), country of residence, company name, address, password (hashed), activated?, created | Main database |
| **ProviderProfile*** | Public provider info | category (Resort / Hotel / Motel-Hostel / Homestay), logo image, description | Main database |
| **ActivationToken** | Email activation link | token, account, expires, used? | Main database |
| **Country / City*** | Fixed list of allowed places | code, name, time zone, country | Main database (seeded) |
| **Branch** | One property at one address | provider, name, address, city, country, time zone | Main database |
| **RoomListing*** | One type of room with a quantity | branch, name, bed type, quantity, price per night, max guests, description, discount package | Main database |
| **RoomImage** | Photos of a room | room, file location, display order | Main database |
| **Amenity / RoomAmenity*** | Fixed amenities and which rooms have them | code, label / room + amenity | Main database |
| **ArchivedRoomListing*** | Deleted rooms, kept for history (PP-ROOM-S04) | same fields as RoomListing, plus archived time | Main database, separate table |
| **DiscountPackage** | Premium discount offer | provider, name, percent, active?, cancelled time | Main database |
| **PriceQuote*** | Locked price and 15-min room hold before payment | customer ID, room, branch, dates, rooms, guests, membership, total, discount used, expires, used by booking? | **Booking shard** for the branch's country |
| **Booking*** | A reservation (our main resource) | quote, customer ID (from CP), room, branch, dates, rooms, adults, children, status, cancelled by, payment reference, amount paid, workflow-archived? | **Booking shard** for the branch's country |
| **ReturnPayout*** | Money sent back to the customer | booking, PayPal reference, amount, status, failure reason | Same shard as its booking |
| **OutgoingMessage*** | Notices waiting to be sent to CP | type, content, tries, next try time, sent? | Same shard as its booking |
| **PmsSubscription** | The provider's $200/year plan | provider, start, end, payment reference, status | Main database |

**Not stored by us** (owned by CP, or kept only in Redis):

- customer details and membership;
- reviews and ratings (a short-term copy goes in the cache);
- revoked login tokens (Redis);
- failed-login counts (Redis).

---

## Part 2: Entity Decisions

### E01. Account and profile: one table or two

**What we're deciding:** Registration fields (email, phone, password…) and profile fields (category, logo, description) could sit together or apart. The SRS treats them as separate steps: profile details are "outside the registration form".

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§2.1 intro** (PP SRS p.2): One account per provider, used by the receptionist; property details belong to the profile, outside the registration form.
> - **PP-REG-S01** (PP SRS p.3): Registration uses only email, phone, country, company name, address, password and repeat password.

| Option | Good | Bad |
|---|---|---|
| **Two tables: Account and Profile** | Login code never touches profile data. Matches the SRS split. Easy to explain in the data-model review. | One extra join when showing the profile. |
| One table | Simpler queries. | A wide table mixing login secrets with public info. Easy to leak the password hash by accident. |

**Recommendation:** Two tables, linked one-to-one.

---

### E02. Places: fixed list or typed text

**What we're deciding:** Branch city and country must be inside our sub-region (PP-ROOM-S01). They must also match CP's event cities exactly.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-ROOM-S01** (PP SRS p.6): Branch city and country must be in the squad's sub-region.
> - **PP-REG-S04** (PP SRS p.3): Country of residence is a selectable list, not the phone code or accommodation country.

| Option | Good | Bad |
|---|---|---|
| **Fixed Country and City tables, loaded at setup** | No spelling mismatches. Each city carries its time zone. Easy to enforce "inside our sub-region". | We must prepare the list (about 20 cities per country is plenty). |
| Free text | No setup. | "Saigon" vs "Ho Chi Minh City" breaks search and event matching. |

**Recommendation:** Fixed tables, shared with CP through the contract (see D09 in decisions.md).

---

### E03. Room listing vs individual rooms

**What we're deciding:** The SRS says "each listing represents a room with a quantity". Do we also track individual room numbers (Room 101, 102…)?

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-ROOM-S02** (PP SRS p.6): Each room listing represents a room with a quantity.

| Option | Good | Bad |
|---|---|---|
| **Listing with a quantity only** | Exactly what the SRS asks for. Availability is simple maths (see D11). | The receptionist can't assign a specific room number. |
| Listing plus one row per physical room | Realistic. | A lot of extra screens and logic the SRS doesn't ask for. |

**Recommendation:** Quantity only.

---

### E04. Storing amenities

**What we're deciding:** Each room has some of the fixed amenities (WiFi, Kitchen…).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-ROOM-S06** (PP SRS p.7): Represent the four amenities and keep the provider's category.
> - **PP-ROOM-M01** (PP SRS p.7): Add/remove amenity and classification assignments using fixed classifications.

| Option | Good | Bad |
|---|---|---|
| **Amenity table plus a link table (room ↔ amenity)** | Clean. Easy to filter in search. Easy to show in the data model. The list can grow. | One more table. |
| A list column on the room (e.g. `["FREE_WIFI","KITCHEN"]`) | Fewer tables. | Harder to enforce valid values. Weaker in the data-model review. |

**Recommendation:** Link table. The same pattern works for any other fixed classification.

---

### E05. Deleting rooms that have bookings

**What we're deciding:** Deleting a room must move it to a separate archive table and keep its ID (PP-ROOM-S04). But bookings point at that room. If the room row moves, the link breaks.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-ROOM-S04** (PP SRS p.6): Deletion, subject to booking restrictions, moves the room to a separate archive table; keep identity and references; exclude the archive from active lists and searches.
> - **§2.4 intro** (PP SRS p.6): Preserve active reservations/bookings and necessary references.

| Option | Good | Bad |
|---|---|---|
| **Bookings copy the room name, branch name and price when made, and keep the room ID without a strict database link** | Bookings stay readable forever, even after the room is archived. Bookings live in a different database (shard) anyway, so a strict link isn't possible there. | The copied text won't update if the room is renamed. That's actually correct: the booking shows what was booked. |
| Never really move: mark the room "deleted" | No broken links. | Breaks the SRS rule: it must move to a separate archive table. |
| Block deleting rooms that have any booking | Safe. | Rooms can never be removed. Annoying for providers. |

**Recommendation:** Bookings keep a copy of the key details. Deletion is blocked only while the room has **upcoming** pending or confirmed bookings. Otherwise the room moves to the archive table in one step, so it can never end up half-moved.

---

### E06. Where the price quote and hold live

**What we're deciding:** The quote (D03) fixes the price **and holds the rooms for 15 minutes** (D04). PP checks it when the booking arrives, and the availability rule (D11) counts unexpired quotes.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-DISCOUNT-S02** (PP SRS p.12): Document eligibility timing and the effect of policy changes on existing bookings.
> - **PP-BOOK-S02** (PP SRS p.9): Pending bookings reserve rooms with no automatic expiry. The short hold is separate from this.
> - **BE-M07** (Common Req p.10): Shard Primary Resource data and run queries against the relevant shards.

| Option | Good | Bad |
|---|---|---|
| **A table in the booking shard for the branch's country** | Holds and bookings sit together, so availability is one query and one lock: no double-booking across two databases. Kept for history, so it shows what the customer was quoted. Easy to debug. | Old quotes pile up (tiny, harmless). |
| A table in the main database | Next to rooms and discounts. | Availability would need data from two databases at once, and locking across two databases is hard. Risk of double-booking. |
| Redis, auto-deleted after 15 minutes | Cleans itself up. | Can't lock it together with bookings. Gone after expiry, so no record of why a price was charged. |

**Recommendation:** A table in the booking shard.

- Quote IDs carry the country prefix, like bookings (E09).
- When the booking arrives, the quote is marked "used", so it can't be booked twice.
- Expired quotes stay as history but stop counting as holds.

---

### E07. Booking status: one field or several

**What we're deciding:** A booking has a reservation state (pending, confirmed, cancelled), a payment state and a money-back state. The contract says these must stay separate.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-MONEY-M03** (PP SRS p.9): Distinguish a cancelled booking from a pending, failed or successful return payout.
> - **BOOK-02** (API contract v0.2): Reservation status and payment status must stay separate.

| Option | Good | Bad |
|---|---|---|
| **Separate fields: booking status, plus a separate ReturnPayout record** | Clear. "Cancelled but money-back failed" is easy to show. Matches the contract. | More fields to keep consistent. |
| One combined status (e.g. `CANCELLED_REFUND_PENDING`) | One field. | The number of combinations explodes. Hard to change. |

**Recommendation:** Separate fields.

- **Booking status:** `PENDING`, `CONFIRMED` or `CANCELLED`.
- **Payment:** a booking only exists after payment, so it is always paid. No payment status field is needed.
- **Money-back:** its own record.

---

### E08. Money-back payment: columns on the booking or its own table

**What we're deciding:** A money-back payment can fail and be tried again.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-MONEY-M03** (PP SRS p.9): Report the payment provider's failure cause; keep original payment and payout references after cancellation.
> - **PP-MONEY-M02 evidence** (PP SRS p.9): The payout has its own reference.

| Option | Good | Bad |
|---|---|---|
| **Its own table (one row per attempt)** | Keeps every attempt and its failure reason (the SRS wants the failure cause). Retries are easy. | One more table. |
| Columns on Booking | Simpler. | A retry overwrites the first failure, so the history is lost. |

**Recommendation:** Own table, stored in the same shard as its booking.

---

### E09. IDs for records

**What we're deciding:** What ID format to use. Bookings will live in two separate databases, so the usual 1, 2, 3 numbering would produce two different bookings both numbered "1".

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **BE-M07** (Common Req p.10): Shard Primary Resource data and query the relevant shards.

| Option | Good | Bad |
|---|---|---|
| **Random unique IDs (UUIDs), with a country prefix on bookings** (e.g. `US-3f2a…`) | Never collide across shards. Hard to guess. From the prefix PP knows which shard to look in, with no lookup. | Long and ugly in URLs. |
| Counting numbers per shard | Short. | Duplicates across shards. Easy to guess other people's bookings. |
| Counting numbers from one central counter | Short, no duplicates. | Every booking waits on one central counter. Defeats the point of splitting. |

**Recommendation:** UUIDs everywhere. Bookings get the country prefix so we can route to the right shard.

---

### E10. Storing money

**What we're deciding:** How to store prices and payment amounts.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§3.2** (API contract v0.2): Money is a { amount, currency } object; precision and rounding need team agreement.

| Option | Good | Bad |
|---|---|---|
| **Whole numbers of the smallest unit (cents) plus a currency code** | No rounding errors. PayPal works the same way. | Divide by 100 when displaying. |
| Decimal numbers (e.g. 49.99) | Reads naturally. | Rounding bugs if any code uses floating-point. |

**Recommendation:** Cents plus currency code. The contract keeps its `{ amount, currency }` shape.

---

### E11. Booking workflow archive (PP-ROOM-M02)

**What we're deciding:** The receptionist can "archive" a booking from their work lists. This is different from cancelling a booking or deleting a room.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-ROOM-M02** (PP SRS p.7): Show related bookings in workflow lists, newest pending first; allow archiving from the active workflow while preserving data. Distinct from cancellation or room deletion.

| Option | Good | Bad |
|---|---|---|
| **An "archived from my list" flag on the booking** | The booking stays exactly where it is, so no data is lost. Lists just hide flagged ones. | None that matter. |
| Move to a separate table | Mirrors room deletion. | Not required for this feature. More code. Links break. |

**Recommendation:** A flag plus the time it was archived.

---

## Part 3: Architecture Decisions

### A01. Backend framework

**What we're deciding:** The course allows Spring Boot, Nest.js, or Node.js with Express. Medium needs clear modules with public and private parts (BE-M01 to BE-M06).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§1 Purpose** (Common Req p.2): Backend options: Spring Boot, Nest.js, or Node.js with ExpressJS.
> - **BE-M01** (Common Req p.9): Modular monolith; each module is a bounded context for a feature or feature group.

| Option | Good | Bad |
|---|---|---|
| **Spring Boot (Java) with Spring Modulith** | Very mature. Spring Modulith treats each top-level package as a module and can automatically check, in a test, that no module uses another's private code. That's strong evidence for BE-M03/M04. Built-in scheduling, security and database tools. | Different language from the React frontend. Heavier setup than Node. |
| Nest.js (TypeScript) | Built around modules. Same language as the frontend. | Not our pick: the team is going with Spring Boot. |
| Express | Simplest to start. | No module structure. Easy to break boundaries by accident. |

**Recommendation:** Spring Boot 3 with Spring Modulith, Java 21, Maven or Gradle (pick one for the whole team).

**Decided:** Spring Boot (22 Nov 2026)

---

### A02. Database

**What we're deciding:** The course allows MySQL, MongoDB or PostgreSQL. We need:

- full-text search across several fields (PP-SEARCH-M01);
- safe booking under load, with no double-booking;
- two shards for bookings.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§1 Purpose** (Common Req p.2): Database options: MySQL, MongoDB or PostgreSQL.
> - **PP-SEARCH-M01** (PP SRS p.8): Multi-field full-text search.

| Option | Good | Bad |
|---|---|---|
| **PostgreSQL** | Strong built-in full-text search over several fields, with weights (a name match counts more than a description match). Reliable locking to stop double-booking. Easy to run twice in Docker for two shards. | Full-text search setup takes some learning. |
| MySQL | Familiar to many. Has full-text search. | Weaker full-text search options. Otherwise similar to PostgreSQL. |
| MongoDB | Flexible documents. Built-in sharding. | Real sharding needs several extra servers. Only one text-search index per collection. Multi-step booking safety needs extra setup. Relationships (provider → branch → room) fit tables better. |

**Recommendation:** PostgreSQL.

**Decide with:** PP only

---

### A03. How to split bookings into shards

**What we're deciding:** We already lean toward splitting by country (D27 in decisions.md). This decision is about how to actually do it.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **BE-M07** (Common Req p.10): Shard Primary Resource data and run queries against relevant shards.

| Option | Good | Bad |
|---|---|---|
| **Two separate PostgreSQL databases (one per country). The Booking module's data layer picks the right one** | Clearly real sharding, easy to show the assessor (two containers, two databases). Simple rule: `US-` booking → US database, `CA-` → Canada database. | Our code must handle picking the database. Listing a customer's bookings across both countries means asking both and merging. |
| One database with the table split into partitions | PostgreSQL does it automatically. | It's still one database, so an assessor may say it's not sharding. Risky. |
| A sharding add-on (e.g. Citus) | Automatic. | Extra technology to learn and deploy. Overkill. |

**Recommendation:** Two separate databases. Rooms, accounts and everything else stay in one main database. The Booking module's data layer is the only code that knows about shards.

**Decide with:** PP only

---

### A04. Module list

**What we're deciding:** How to cut the backend into modules. Each module owns one business area and its own tables.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **BE-M01** (Common Req p.9): Each module is a bounded context for a business feature or related group, with internal N-tier layers or another pattern.

| Option | Good | Bad |
|---|---|---|
| **About 9 modules, one per feature group** | Matches the SRS sections, so the assessor can map features to modules easily. Each person can own one or two. | More folders. |
| 3–4 big modules (Accounts, Rooms, Bookings, Integrations) | Fewer boundaries to manage. | Big modules blur responsibilities. Weaker for BE-M01 ("bounded context per feature group"). |
| One module per entity | Very fine-grained. | Lots of cross-module calls for one feature. Over-split. |

**Recommendation:** About 9 modules:

| Module | Owns | Talks to |
|---|---|---|
| **Auth** | Accounts, activation, login, lockout, logout | Email service, Redis (tokens) |
| **Profile** | Provider profile, logo upload and resize | Auth |
| **Property** | Places, branches, rooms, images, amenities, room archive | n/a |
| **Search** | Search and paging for CP | Property, Rating, cache |
| **Discount** | Discount packages, room ↔ package | Property |
| **Booking** | Quotes, bookings, availability, approve and cancel, booking shards | Property, Discount, Payment, CP |
| **Payment** | PayPal: check payments, send money back, check payout status, PMS subscription payment | PayPal, Booking |
| **Rating** | Getting ratings from CP, cache, stats page | CP, cache |
| **Event** | Live connection with CP, top-two picking | Search or Property, Rating |

Shared plumbing such as partner sign-in checks, the CP sender and outgoing message retries goes in a small "common" area, not a business module.

**Decide with:** PP only

---

### A05. How modules talk to each other

**What we're deciding:** Medium says other modules may only use a module's public part, never its private code (BE-M03/M04). Each module also has separate public and private data shapes (BE-M05/M06). How do we keep everyone honest?

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **BE-M02** (Common Req p.10): Presentation → business logic → repository; presentation never calls repositories directly.
> - **BE-M03 / BE-M04** (Common Req p.10): Other modules use only a module's external service API, exposed through interfaces; internal APIs stay private.
> - **BE-M05 / BE-M06** (Common Req p.10): Return only needed data via DTOs; keep internal and external DTOs separate.

| Option | Good | Bad |
|---|---|---|
| **Each module's top package holds only its public interface and shared data shapes. Everything else goes in an `internal` sub-package. A Spring Modulith test fails the build if any module reaches into another's `internal` code** | Rules are enforced, not just hoped for. The failing test is good demo evidence. Modulith can also draw module diagrams for us. | One test class to add. |
| Package convention plus code review only | No setup. | Someone will break it under deadline pressure. |

**Recommendation:** Public top package plus `internal` sub-package per module, checked by the Modulith test. Inside each module, the layers are fixed:

- the **controller** (receives web requests) calls only the **service**;
- the **service** calls only the **repository** (database code).

**Decide with:** PP only

---

### A06. Partner requests vs website requests

**What we're deciding:** Our backend serves two different callers: our own website (receptionist) and CP's backend.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **INT-M02 / INT-M03** (Common Req p.14): Provide the partner the services it needs; only the trusted partner may call them.
> - **BE-M05** (Common Req p.10): Don't expose unrelated or sensitive data.

| Option | Good | Bad |
|---|---|---|
| **Same app, separate paths: `/api/v1/...` for our website, `/partner/v1/...` for CP. Different sign-in checks on each** | One app to deploy. The paths make it obvious which is which. Partner sign-in can never be used on website routes, and the reverse. | Must make sure each path uses the correct check. |
| A separate app just for partner requests | Strong separation. | Two apps sharing the same modules. Breaks the "one modular app" idea. |

**Recommendation:** Same app, separate paths and checks. Partner controllers live in each module next to the website controllers and call the same services.

**Decide with:** PP only

---

### A07. Redis setup

**What we're deciding:** The SRS says token revocation needs a **dedicated** Redis (PP-LOGIN-M04). We also want Redis for the cache (BE-M08) and failed-login counts.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-LOGIN-M04** (PP SRS p.4): Use a dedicated Redis instance to store and check JWE revocation status.
> - **BE-M08** (Common Req p.10): Redis caching with stated expiry/invalidation.

| Option | Good | Bad |
|---|---|---|
| **Two Redis containers: one for login tokens and lockouts, one for the cache** | Meets "dedicated" exactly. Clearing the cache can never log everyone out. | One more container. |
| One Redis for everything | Fewer containers. | Arguably breaks "dedicated". Risky in the interview. |

**Recommendation:** Two Redis containers.

**Decide with:** PP only

---

### A08. Background jobs

**What we're deciding:** Two jobs must run on their own: checking money-back status with PayPal (D05) and retrying notices to CP (D20).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-MONEY-M03** (PP SRS p.9): Report actual payout status, including pending or failed.
> - **BOOK-04** (API contract v0.2): Notification delivery/retry to be agreed.

| Option | Good | Bad |
|---|---|---|
| **A timer inside our backend (runs every minute)** | No extra technology. Spring's built-in `@Scheduled` does it in a few lines. | If we ever run two copies of the backend, both would run the job. Not a problem at Medium. |
| A separate job system (e.g. Quartz, or a queue on Redis) | Scales and has built-in retries. | Extra moving parts for two small jobs. |

**Recommendation:** A timer inside the backend.

**🔄 Update (28 Dec 2026, #144):** the notice sender checks every second, not every minute, and we now run two backend copies. Both run it safely: the copy that takes a notice holds it for 5 minutes, so the other skips it. The payout jobs will use ShedLock instead (rationale §4.16).

**Decide with:** PP only

---

### A09. Where images are stored

**What we're deciding:** Room photos and the provider logo. The logo must be resized and compressed automatically (PP-PROFILE-M01).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-PROFILE-M01** (PP SRS p.6): Upload and display a logo; automatically resize and compress it to a team-defined size.
> - **PP-ROOM-S05** (PP SRS p.6): Multiple images per room, returned with room details.
> - **§2.4 intro** (PP SRS p.6): Teams define image limits.

| Option | Good | Bad |
|---|---|---|
| **A folder on the server (a Docker volume). Resize with a Java image library (e.g. Thumbnailator) on upload. Store only the file path in the database** | Simple. Free. Works offline in the demo. | Files live on one machine. Fine for us. |
| A local file-storage server (e.g. MinIO) | Behaves like cloud storage. | One more container to run and explain. |
| A cloud image service (e.g. Cloudinary) | Resizing built in. | Needs internet and an account. Resizing "by someone else" may not count as our feature. |

**Recommendation:** A folder volume, resizing on upload: logo 256×256, room photos at most 1280 px wide, saved as compressed JPEG or WebP. Maximum 10 photos per room and 5 MB per upload.

**🔄 Update (29 Nov 2026): files go to Cloudflare R2.** On Render (A17) a disk belongs to one instance, so the two backend instances (S04) cannot share a folder volume. Provider logos and room photos now go to **Cloudflare R2**, an outside file store.

- **What stays the same:** the backend still resizes on upload (our feature, PP-PROFILE-M01), with the same sizes and limits. The database still stores only the file's key (`provider_profile.logo_path`, `room_image.file_path`). No table change.
- **How images are shown:** files are readable by public link, so the website and CP load them straight from R2. Only the backend can upload or delete; its R2 keys live in environment variables. File names are random, so links cannot be guessed from IDs.
- **Development:** S3Mock runs in Docker on our own machines. It speaks the same language as R2 (the S3 API), so the code is the same and only the settings change. (🔄 19 Dec: was MinIO, but its image is no longer on Docker Hub, #143.)
- **Why R2:** free up to 10 GB with no download charges; both backend instances use it without extra setup; no extra Render service or disk to pay for and keep running.
- **Rejected: MinIO as our own Render service.** A disk needs a paid service, it is one more thing to keep awake and back up, and as a private service every image would have to pass through our backend to reach CP.
- **Cost:** an outside dependency, like PayPal and Gmail. DEP-M02 asks us to Dockerize "monoliths, databases, caches and the frontend"; a file store is not on that list, and we say this in the report. Signing up needs a card, even on the free plan.

**Decide with:** PP only

---

### A10. Sending activation emails

**What we're deciding:** Registration must send an activation email (PP-REG-S03).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-REG-S03** (PP SRS p.3): Send an activation email; allow password login only after activation.

| Option | Good | Bad |
|---|---|---|
| **A test mail-catcher in Docker (e.g. Mailpit) during development; a real Gmail sender for the final demo** | Dev: instant, no spam risk, every email visible in a web page. Demo: real email arrives on a phone. | Two settings to manage (just an environment switch). |
| Real email everywhere | Realistic. | Rate limits, and test accounts get flagged as spam. |
| Mail-catcher only | Simplest. | An assessor may want to see a real email arrive. |

**Recommendation:** Mail-catcher for development, real sender for the demo.

**Decide with:** PP only

---

### A11. Live connection server location

**What we're deciding:** Where the live event connection with CP runs (D23 in decisions.md).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-EVENT-M01** (PP SRS p.14): Reply to CP through a real-time socket message.
> - **ARCH-D05** (Common Req p.4): Name the channel used: REST, Socket or Kafka.

| Option | Good | Bad |
|---|---|---|
| **Inside our backend, as part of the Event module** | No extra app. Can call Search and Rating directly through their public parts. | It shares the backend's resources (not a problem at our scale). |
| A separate small app | Isolated. | Breaks the single-app design. Needs its own copy of the ratings and search data. |

**Recommendation:** Inside the backend.

**Which kind of live connection** (this changes with Spring Boot): Spring has no official Socket.IO support, so we pick from:

| Option | Good | Bad |
|---|---|---|
| **Spring's own WebSocket with STOMP messaging** | Official and well documented. Built into Spring. Spring Security can check CP's pass when it connects. Clients exist for Java (Spring) and JavaScript (`@stomp/stompjs`), whatever CP uses. | No built-in "reply to this exact message", so each message carries a request ID for matching (already in the contract). |
| An unofficial Java Socket.IO server (netty-socketio) | Works with normal Socket.IO clients, including "reply to this message". | Not maintained by Spring or Socket.IO. Runs on its own port, outside Spring's security. Risky if it breaks near the demo. |
| Plain WebSocket, our own message format | No extra protocol. | We build message types, matching and reconnects ourselves. |

**Recommendation:** WebSocket with STOMP. This fits the contract draft: CP sends a normal request with the event, PP replies "accepted" with a request ID, then pushes the top-two message over STOMP with the same request ID.

**Decide with:** CP (they must use a STOMP client)

---

### A12. Frontend framework

**What we're deciding:** Frontend for the receptionist: rooms, bookings, discounts, ratings, profile. The course allows React, Vite or Next.js.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§1 Purpose** (Common Req p.2): Frontend: React-based frameworks such as React, Vite or Next.js.
> - **§5 intro** (Common Req p.9): Deploy frontend and backend as separate systems, neither embedded in the other.

| Option | Good | Bad |
|---|---|---|
| **React with Vite** | Fast. Simple. A plain website with no server-side code to explain. The UI/hook/service split (FE-L01 to FE-L04) is easy to show. | We pick our own router and data tools. |
| Next.js | Popular. Built-in routing. | Server-side features we don't need, which blur the line between frontend and backend. The course wants them clearly separate. |

**Recommendation:** React with Vite.

**Decide with:** PP only

---

### A13. Frontend folder structure (Medium modularized components)

**What we're deciding:** Medium requires:

- shared basic pieces (buttons, labels) in their own folder (FE-M01);
- each business component packaged with its own UI, hooks, service calls and styles in separate files (FE-M02/M03).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **FE-M01** (Common Req p.12): Common display elements (buttons, labels) are configurable reusable components in a separate folder.
> - **FE-M02 / FE-M03** (Common Req p.12): Each component package keeps its presentation, subcomponents, service calls, handlers and CSS in separate files, preserving UI/hook/service separation.
> - **FE-S01** (Common Req p.11): Grouping by concern (pages, components, hooks, services) is the Simplex layout.

| Option | Good | Bad |
|---|---|---|
| **`components/common` for shared pieces, `features/<area>/` for each business area (each with `ui/`, `hooks/`, `services/`, `styles`), `state/` for shared state** | One-to-one with the course rules. Features match the backend modules, which is easy to explain. | Some duplication of folder skeletons. |
| Group by type (`pages/`, `hooks/`, `services/` at the top) | Familiar. | That is the basic-level layout (FE-S01), not Medium. Could lose marks. |

**Recommendation:** Group by business area. Feature folders: auth, profile, property (branches and rooms), bookings, discounts, ratings, subscription.

**Decide with:** PP only

---

### A14. Frontend shared state

**What we're deciding:** How the website keeps data shared across pages: who is logged in, and loaded data.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **FE-L05** (Common Req p.11): Global state lives in a separate state-management layer; hooks coordinate UI access to it.

| Option | Good | Bad |
|---|---|---|
| **A data-fetching library (e.g. TanStack Query) for server data, plus a tiny store (e.g. Zustand) for login state** | Handles loading spinners, caching and refresh automatically. Very little shared state left to manage. | Two small libraries to learn. |
| Redux for everything | Well known. | Lots of boilerplate for a small app. |
| React context only | No libraries. | Re-renders and messy refresh logic as the app grows. |

**Recommendation:** TanStack Query plus a small store, kept in the separate `state/` folder (FE-L05).

**Decide with:** PP only

---

### A15. Which modules go in the two backend component diagrams

**What we're deciding:** Milestone 1 needs exactly two backend component diagrams (ARCH-D02). Each chosen module must talk internally, with CP **and** with an outside system.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **ARCH-D02** (Common Req p.4): Exactly two backend component diagrams; each chosen module's parts talk to each other AND to the partner subsystem AND to an external system.

| Option | Talks to CP | Talks to an outside system | Fits? |
|---|---|---|---|
| **Booking** | ✅ Bookings, cancellations, booking list | ✅ PayPal (through Payment) | ✅ Best example: it's our main resource |
| **Payment** | ✅ Sends money-back results to CP | ✅ PayPal | ✅ |
| Auth | ❌ | ✅ Email | ❌ |
| Rating | ✅ | ❌ (Redis is ours, not outside) | ❌ |
| Event | ✅ | ❌ | ❌ |

**Recommendation:** Booking and Payment.

**Decide with:** PP only

---

### A16. Which parts go in the two frontend component diagrams

**What we're deciding:** Medium requires two related business components, or one business component and one shared component (ARCH-D03).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **ARCH-D03** (Common Req p.4): Exactly two frontend component diagrams; for modularized components pick two related business-domain components, or one domain plus one reusable component.

| Option | Good | Bad |
|---|---|---|
| **Bookings feature + Property (rooms) feature** | Both are core, they are related (bookings show rooms), and both call the backend. | Two big diagrams to draw. |
| Bookings feature + a shared component (e.g. a data table) | Shows reuse clearly. | The shared side is a bit thin. |

**Recommendation:** Bookings plus Property.

**Decide with:** PP only

---

### A17. Deployment on machines

**What we're deciding:** Medium needs the system across multiple connected machines, with everything in Docker (DEP-M01/M02).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **DEP-M01** (Common Req p.13): Spread the system over multiple networked machines, e.g. one team's frontend and backend on one machine, the other team's on another.
> - **DEP-M02** (Common Req p.13): Dockerize all monoliths, databases, caches and the frontend.

| Option | Good | Bad |
|---|---|---|
| **One machine for all of PP (frontend, backend, 3 databases, 2 Redis, mail-catcher) on Docker Compose; CP on another machine** | Matches the course's own example. One command starts everything. Easy to rehearse. | That one machine needs about 8 GB of memory. |
| Split PP across two machines (frontend on one, backend and data on the other) | Shows more distribution. | More network setup. More things to break in the demo. No extra marks at Medium. |

**Recommendation:** One PP machine with one Docker Compose file. Test on two laptops on the same Wi-Fi early. Don't leave that to the demo week.

**🔄 Update (29 Nov 2026): we host on Render.** PP and CP each run on Render, every part as its own Docker service:

| Render service | Count | Note |
|---|---|---|
| Frontend | 1 | Docker web service serving the built website |
| Backend | 1 service, 2 instances | No disk, so Render can run two instances and spread requests (S04) |
| PostgreSQL | 3 | Main, booking USA, booking Canada. Official `postgres` image as a private service with a disk, not Render's managed database, so it stays Dockerized (DEP-M02) |
| Redis | 2 | Login and cache. Official `redis` image as a private service; Redis: login has a disk for its save file |

- **No front-door server of our own.** Render's router gives HTTPS and spreads requests across backend instances (D22).
- **Plan for:** a paid always-on plan for the backend (free services sleep after about 15 minutes, so CP's calls and the scheduled jobs would wait); a service with a disk runs only one instance; room images can no longer sit on a disk shared by both backend instances, so they go to Cloudflare R2 (A09).
- ~~**To check with Dr. Tri:** do separate Render services count as separate machines for DEP-M01?~~ 🔄 4 Dec: confirmed, Render is fine.
- 🔄 4 Dec: a nightly job copies the three PostgreSQL databases (`pg_dump`) to R2, because self-run databases have no automatic backups.

**Decide with:** CP (they need our machine's address)

---

### A18. Repository layout

**What we're deciding:** The frontend and backend must be deployed separately. Do they live in one repository or two?

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§5 intro** (Common Req p.9): Frontend and backend deployed as separate systems.
> - **TW-S02** (Common Req p.6): One squad GitHub org holding the API contract and both teams' repos.
> - **M2-D01** (Common Req p.4): GitHub contribution evidence is part of the submission.

| Option | Good | Bad |
|---|---|---|
| **One `provider-portal` repository with `frontend/` and `backend/` folders, each with its own Dockerfile** | One board and one place for evidence. Easy to change both sides together. Still deployed as separate containers. | The repository is a bit bigger. |
| Two repositories | Strict separation. | Contribution evidence and history are split across two places. |

**Recommendation:** One repository, two folders.

**Decide with:** PP only

---

### A19. Testing against CP before they are ready

**What we're deciding:** We need to build against CP's requests (ratings, notifications) before CP has finished them. Medium demos must use the real CP.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **INT-M01** (Common Req p.14): Consume the actual partner's data through REST.
> - **§7 intro** (Common Req p.14): At Medium, real-partner REST replaces the Simplex permission to demo against mocks.

| Option | Good | Bad |
|---|---|---|
| **A small fake CP built from the contract examples for development only; switch to real CP for staging and demo** | We're never blocked. The contract examples become test data. | A small extra piece to maintain. Must be switched off for the demo. |
| Wait for CP | No extra work. | We could be blocked for weeks. |

**Recommendation:** A fake CP for development, chosen with one setting in the `.env` file.

**Decide with:** CP (they may want a fake PP too, so share the idea)

---

## Summary

| # | Topic | Recommendation |
|---|---|---|
| E01 | Account vs profile | Two tables |
| E02 | Places | Fixed country and city tables |
| E03 | Rooms | Listing with a quantity only |
| E04 | Amenities | Link table |
| E05 | Deleting booked rooms | Bookings copy key details; block delete only if upcoming bookings exist |
| E06 | Price quote and hold | Table in the booking shard |
| E07 | Booking status | Separate status fields; money-back in its own record |
| E08 | Money-back | Own table, one row per attempt |
| E09 | IDs | UUIDs; bookings prefixed by country |
| E10 | Money | Cents plus currency code |
| E11 | Workflow archive | Flag on booking |
| A01 | Backend | Spring Boot 3 with Spring Modulith (decided) |
| A02 | Database | PostgreSQL |
| A03 | Shards | Two separate booking databases |
| A04 | Modules | About 9 modules by feature group |
| A05 | Module rules | Public package plus `internal`, checked by Modulith test |
| A06 | Partner vs website | Same app, separate paths and checks |
| A07 | Redis | Two containers |
| A08 | Background jobs | Timer inside backend |
| A09 | Images | Folder volume, resize on upload. 🔄 29 Nov: Cloudflare R2 (S3Mock in development) |
| A10 | Email | Mail-catcher for dev, real sender for demo |
| A11 | Live connection | Inside backend, WebSocket with STOMP |
| A12 | Frontend | React with Vite |
| A13 | Frontend folders | Group by business area |
| A14 | Frontend state | TanStack Query plus a small store |
| A15 | Backend diagrams | Booking and Payment |
| A16 | Frontend diagrams | Bookings and Property |
| A17 | Machines | One PP machine, Docker Compose. 🔄 29 Nov: Render, one Docker service per part |
| A18 | Repository | One repository, two folders |
| A19 | Building before CP is ready | Fake CP for development only |

## Open Questions

- Maven or Gradle for the whole team (A01)?
- ~~Is CP happy to use a STOMP client for the live event connection (A11)?~~ Yes; in v0.5 both the event request and reply go over it (D23).
- Which Render plan does each service need? Free services sleep; the backend must stay awake for CP and its scheduled jobs (A17).
- ~~Do we want the receptionist to see live booking updates on their screen?~~ 🔄 4 Dec: no, dropped (S09).
- What does "max guests per room" mean for the quantity rule? The SRS only requires rooms ≤ adults + children. Decide whether we also cap guests per room.
