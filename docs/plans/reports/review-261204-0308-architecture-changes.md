# Architecture changes after the mock instructor review (4 Dec)

**Why this exists.** We ran a strict mock marking of the report rewrite. It found holes in the design itself, not just the wording. We redesigned each one from the requirements up. This doc lists every change so each owner can check the parts that touch their slice before the report is updated.

**What to do.** Read the changes with your name on them. Reply on the PR with "agree" or say what's wrong. Changes marked **CP** also need CP's OK (message at the bottom).

**Status:** changes 1–10 and 12–15 agreed by billybean93; change 11 (hosting) open. Changes 16–29 (round 2) 30–40 (round 3) 41–47 (round 4) 48–50 (round 5) 51–52 (round 6) and 53 (round 7, clean) made at billybean93's request, for owners to check.

---

## 1. Free-room count: use the busiest night

**Owners to check:** S3 Lam (report 3.5, 6.6), S4 Dong (quote, booking)

**Hole.** The count subtracted every booking that touches the requested dates. Example: 2 rooms, one booked nights 1–2, one booked nights 3–4. A request for nights 1–4 showed 0 free, but each night has 1 room free. It never overbooks, but it turns away real customers, and the report called it "exact".

**New rule.** For the requested nights, count rooms taken on each night (bookings plus live holds), take the busiest night, and subtract it from the room quantity.

**What changes.** No tables. Same query location (the booking database for the branch's country), same room lock. Report text in 3.5 and 6.6.

## 2. Event top two: ask and answer on the same live connection

**Owners to check:** S3 Lam (Event, report 5.3, 6.6). **CP**

**Hole.** We run 2 backend servers. CP's live connection sits on one of them, but CP's EVENT-01 request (a normal POST) can land on the other, which then can't push the answer. About half the answers would be lost. This breaks PP-EVENT-M01 (Medium).

**New design.** CP sends the event request down the live connection it already holds. The server that receives it is the one holding the connection, so it replies on that same connection, only to CP. Nothing to relay between servers. If the connection drops, CP reconnects and resends with the same `requestId` (read-only, safe to repeat).

**What changes.**
- Contract v0.5: EVENT-01 becomes a STOMP send instead of a REST POST; the reply goes to CP's own queue instead of the broadcast topic.
- D23 revised: we rejected this option before because we thought it needed Socket.IO. STOMP supports reply-to-sender natively.
- **Stretch S09 (live booking updates for receptionists) dropped**: not Medium, and it has the same two-server problem.
- Open item 6 closes.

## 3. Money: the provider pays refunds from its own account, to whoever paid

**Owners to check:** S5 Duc Anh (payment, report 3.7, 5.5, 6.3), S1 Huy (security, report 3.3, 6.5), S4 Dong (BOOK-01). **CP**

**Holes.**
- PP-MONEY-M02 says the provider issues the payout "from its payment account". We sent refunds from one shared PayPal account of ours.
- We refused typed emails for providers (typo risk), then sent refunds to a customer-typed `payoutEmail`.
- We saved the refund row, then called PayPal straight after. A crash in between left the refund stuck forever.

**New design.**
1. **Setup.** The provider enters their PayPal sandbox app keys once, on the profile page. PP checks them with PayPal, stores them encrypted, never shows them again, and only the Payment module uses them. This replaces "Connect with PayPal".
2. **Pay.** The customer pays the provider in CP. At BOOK-01, PP confirms the payment with PayPal and saves who paid (the payer's PayPal account ID).
3. **Cancel.** One save: booking cancelled, refund row created (pending, not sent), notice to CP queued.
4. **Refund.** A background job sends unsent refunds through PayPal Payouts with the provider's keys, from the provider's account, to the payer. Each refund is tagged with our refund ID, so a retry after a crash never pays twice.
5. **Result.** The same job asks PayPal for the status until it succeeds or fails, then queues a "payout updated" notice to CP.

**What changes.**
- `payoutEmail` removed from the contract (v0.5). Nobody types where money goes.
- "Connect with PayPal" and the PayPal webhook removed. D05 changes: status checks instead of webhook. Stretch S08 (webhook) dropped.
- New security point (S1): PP holds provider keys. Encrypted, write-only, used only by Payment. Real-world upgrade: PayPal's partner program gives permission tokens instead of keys, same flow.
- `provider_payment_account` holds the encrypted keys and the verified merchant ID.
- The $200 PMS fee is PP's own income, so it goes to PP's own PayPal sandbox app with PP's keys, not the provider's. "PP never holds money" means booking money only.
- **To check in the sandbox (S5):** how to get the provider's verified merchant ID from their keys, and that PP can read a payment created by CP's checkout.

## 4. Modules only depend downward

**Owners to check:** S2 Song An (Property, Discount, report 6.1, 6.2), S4 Dong (Booking), S5 Duc Anh (Payment)

**Hole.** Three pairs called each other both ways: Property ↔ Booking, Property ↔ Discount, Booking ↔ Payment. The build check we describe (Spring Modulith) would fail on our own design.

**New dependency order** (arrows point down only):

```
   Search      Event
     │           │
   Booking ──► Payment
     │
   Discount
     │
   Property
     │
   Profile ──► Auth
```

**How each loop breaks.**
- **Booking ↔ Payment.** Gone with change 3: Booking's job asks Payment "send" and "status?" and gets the answer back directly. Payment never calls Booking.
- **Property ↔ Discount.** Property no longer knows discounts exist. The website saves the room, then attaches the discount with a second call to Discount. When a room is archived, Property announces it and Discount removes its link.
- **Property ↔ Booking.** Property owns a "can this room be deleted?" hook; Booking plugs its upcoming-bookings check into it. Booking depends on Property only.

**What changes.** Module table in report 4.1, plus a dependency diagram. The S2 walk-through (5.2) changes: room save and discount attach are two calls.

## 5. Notices to CP: never give up, order doesn't matter

**Owners to check:** S5 Duc Anh, S4 Dong

**Hole.** The report said notices are "never lost" but also "give up after 10 tries". Notices could also arrive out of order.

**New design.**
- **Order:** already solved in contract v0.4. Every notice carries the full current booking and its `updatedAt`, and CP keeps only the newest. We now set `updatedAt` from the database clock, so the two servers can't disagree. The report must explain this.
- **Retries:** never stop. Wait grows 10 s, 30 s, 1 min … up to every 10 minutes. After 10 failures, flag it for the team but keep trying. CP can always re-read with BOOK-02 or BOOK-05.

**What changes.** D20 tweak (our side only, CP unaffected). Report 3.7, 5.5, 6.3.

## 6. Bookings split by country: same choice, correct reasons

**Owners to check:** S4 Dong (3.6, 6.4), Duc Anh (3.2)

**Hole.** We rejected splitting by customer because "lists would hit every database", but our own receptionist list hit both databases. The scalability section contradicted the walk-through.

**New argument.**
1. **Correctness first:** all bookings of one room must live in one database, so "free room?" can be counted and held in one save under one lock. Splitting by customer breaks this. That's the real reason it's rejected.
2. That leaves provider or country. **Country wins:** a new country means a new database and no existing data moves (provider hashing reshuffles data when adding a database); two fixed databases with `US-`/`CA-` IDs are simple to route and show.
3. **Cost:** the US database will be busier. Fix: give it more power first, split further later.

**Design fix.** The receptionist list queries only the countries where that provider has branches (from Property), usually one database. The customer list still queries both and merges.

## 7. Search column: an honest, owned copy

**Owners to check:** S2 Song An (Property), S3 Lam (Search, 3.5, 6.6), S1 Huy (Profile announces changes)

**Hole.** `search_text` copies the provider name, category and city into each room, but the report said "Search keeps no copies" and never said what rebuilds it.

**New design.**
- `search_text` is a deliberate search copy, owned by **Property**.
- Rebuilt in the same save when a room, amenity or city changes.
- Rebuilt when Profile announces "profile changed" (provider name or category), for that provider's rooms. Delay: seconds.
- Report: the main database stores each fact once, with **two deliberate copies**: booking snapshots (R4) and the search column. Open item 9 closes.

## 8. Paid but room gone: one outcome per payment

**Owners to check:** S4 Dong (BOOK-01, 3.6, 5.4), S5 Duc Anh (refunds)

**Holes.**
- If the hold expired, the room was taken, and we started a refund, a retried BOOK-01 (same request ID) found no booking and started a second refund.
- The availability recheck counted the customer's own hold, so taking the last room always failed.

**New rules.**
- **Every payment ends in exactly one outcome: one booking or one refund.** Database: the first refund per payment exists once (unique payment reference + attempt number; attempt 2 after a failed refund is still allowed).
- **BOOK-01 checks in order:** booking with this request ID → return it; refund for this payment → return the same "room gone" answer; only then try to book.
- **Hold still live:** turn it into the booking directly, with no recount; the hold already reserves the room.
- **Hold expired:** recount under the room lock (the expired hold no longer counts); book at the quoted price if free, otherwise refund via change 3.

## 9. Requirements we skipped or misread

**Owners to check:** S4 Dong (item 1), S1 Huy (items 2, 5), S3 Lam (items 3, 4), Duc Anh (item 6)

1. **Rooms vs guests (PP-BOOK-S02).** Quote rejects rooms > adults + children with `400 VALIDATION_FAILED`.
2. **Lockout (PP-LOGIN-M02).** Decided, not a proposal: 5 wrong passwords within 60 s locks the account for 15 min, then it unlocks by itself.
3. **Search "OR" (PP-SEARCH-M01).** Our reading: each word may match any field (room name, amenity, type, city): that's the OR. Every word must match: that's the AND the spec's own example ("Single Bed Free WiFi Homestay") needs. State this reading and quote the example.
4. **Comments on the receptionist's rating page (PP-RATING-S01).** Shown straight from RATING-01 (already in the contract), a page at a time. Statistics cached 10 min; comments not cached.
5. **PP proving itself to CP.** State it: PP signs its own short-lived pass with its own private key (D21); CP checks it with PP's public key. Covers RATING-02 and BOOK-04.
6. **PMS access (PP-PMS-S02).** Stays an open item for the lecturer (no partner squad). The check is one "subscription active?" question in Payment, ready for any future cross-platform feature.

## 10. Search paging: fixed order, pages always full

**Owners to check:** S3 Lam (Search, 3.5, 5.3, 6.6)

**Holes.** The "next page" token had no fixed order behind it. Availability was checked after taking 20 branches, so pages came back short or empty while more matches existed. Sorting by rating can't happen in the database because ratings live in Redis.

**New design.**
- **Fixed order:** best keyword match first (when a keyword is given), then lowest starting price, then branch ID (tie-break only).
- **Fill the page:** read candidate branches from the main database a batch at a time, count free rooms in the country database (change 1), keep branches with a free room, and repeat until there are 20 or no candidates left.
- **Token** = where we stopped reading, not the last result shown. It holds that position itself, so any server can serve the next page.
- The city filter means one country, so availability is always one booking database.
- **No sorting by rating**, stated in the report; CP may re-sort within a page.

## 11. Hosting: does Render count as "machines"? (OPEN)

**Owners to check:** everyone (team decision)

**Hole.** DEP-M01 (Medium) asks for "multiple connected physical PCs or VMs". On Render, PP runs as containers on Render's shared servers, not on a PC or VM we have. Our Medium deployment mark depends on the lecturer accepting Render (open item 3). The report also promises backups without naming a tool.

**Current leaning: stay on Render.** Setting up and securing our own VM (firewall, updates, certificates, access) is too much overhead for the team.

**To do.**
- Ask the lecturer today whether Render counts for DEP-M01. Keep it as open item 3 until answered.
- Name the backup: a Render cron job runs `pg_dump` on the three databases nightly and stores the files in R2.

**Fallback if the lecturer says no:** one VM for PP running one Docker Compose file. Caddy in front gives HTTPS, spreads requests across two backend containers and checks their health. MinIO replaces R2; nightly `pg_dump` into MinIO. Two containers still meet the backup stretch goal ("stop the primary, requests still succeed"). Cost: a dead VM stops everything, and we run the VM ourselves.

## 12. Diagrams

**Owners to check:** S1 Huy (backend container), S4 Dong (Booking), Duc Anh (Payment), S2 Song An (Property frontend). Redrawn by billybean93; owners check.

**Holes.**
- ARCH-D02 asks for two modules whose components "interact with the partner subsystem AND an external system". Booking reaches PayPal only through Payment, and Payment never talks to CP.
- The backend container diagram draws the 9 modules inside the backend: component detail on a container diagram (ARCH-D04).
- Several diagrams disagree with the text or with changes 2–5.

**Decisions.**
- **Keep Booking + Payment.** Our reading: the two selected modules talk to each other and together reach CP (Booking) and PayPal (Payment). State this reading in the report; each diagram shows the full path through the other module as a plain box. Add it to the lecturer question with change 11. Moving PayPal calls and provider keys into Booking just to fit the rubric was rejected: it spreads money secrets across modules.
- **Backend container:** the backend is one box ("Spring Boot modular monolith, 9 modules"). The module order from change 4 becomes its own small figure.

**Redraw list.**

| Diagram | Changes |
|---|---|
| Backend container | Backend as one box; event request and reply on one STOMP connection; Redis cache holds ratings only; notice sender in Booking, not shared |
| Booking component | Clean layout, no crossing lines; CP light-blue dashed; refund job; room-deletion check plugged into Property's hook; remove "weekly old-quote cleanup" (quotes are kept for audit) |
| Payment component | Remove webhook controller and the callback into Booking; add encrypted key store; send-refund and refund-status calls answered directly |
| Property frontend | Room save and discount attach as two calls |
| Frontend container, Bookings frontend | Check only |

## 13. Maintainability argument (report 6.1)

**Owners to check:** S2 Song An (her section is rewritten)

**Hole.** 6.1 never mentioned the backend modules, our main maintainability claim. Limitation 1 (archived codes, fixed with an audit log) was weak; limitation 2's fix ("check every page") was generic.

**New content.**
- **Advantage 1: enforced module boundaries with one-way dependencies (change 4).** The build fails if a module reaches into another's internals; each module is testable alone; the impact of a change is visible (editing Property may affect modules above it, editing Search affects nothing below).
- **Advantage 2: website layers** (kept). UI, hook and service are separate, so each kind of bug has one place to look.
- **Limitation 1: one deployable.** Any change redeploys the whole backend; a bug in one module (e.g. a memory leak in Event) can take bookings down. *Accepted:* far simpler for a 5-person team. *Reduce:* restart the two backend copies one at a time; module tests before deploy; enforced boundaries allow moving a module out later.
- **Limitation 2: the build checks code boundaries, not database ones.** Nothing stops SQL reading another module's table. *Accepted:* one main database keeps setup simple. *Reduce:* one Postgres schema and database login per module, so the database refuses cross-module reads.
- The normalisation point moves to the data section, with the two deliberate copies from change 7. The archived-room and shared-component points are dropped.

## 14. Why Search, Event and Rating are modules with no tables (report 4.1)

**Owners to check:** S3 Lam

**Hole.** These three modules own no tables (Rating only has a cache). The report never argued why they are still modules.

**Argument to add (no design change).**
1. **A module is defined by its rules, not its tables.** BE-M01: one bounded context per feature group. Each maps one-to-one to PP spec 2.5, 2.7 and 2.10, and owns rules no other module has: Search (one result per branch, any-field/every-word reading, page filling and fixed order), Event (top-two ranking, the live connection with CP), Rating (CP ratings connection, batch fetch, cache and expiry). No tables is deliberate: the facts belong to CP, Property, Profile, Discount and Booking.
2. **The dependency order forces them.** Search needs Property, Profile, Discount, Booking and Rating. Inside Property it would make Property call Booking, upward, and the circle from change 4 returns. So Search and Event sit above Booking as their own modules.
3. **Rating sits below both,** so Search and Event can each depend on it downward.

Rejected: merging Search and Event into one "discovery" module. They share almost no rules.

## 15. Writing: arguments, not labels

**Owners to check:** everyone (read your own sections; you must be able to defend them in the interview)

**Hole.** The report read as model-written: Basis lines full of codes the marker can't look up, one identical four-label template for all 24 quality points, and terms that drift.

**Fixes.**
- Drop the Basis lines. Each decision is written as one chain: requirement → what it forces → what we chose → what we rejected and why → what it costs. The requirement is cited inside the sentence. The requirement map in the appendix stays.
- Section 6 keeps two advantages and two limitations per quality, written as short argued paragraphs, not labelled fields.
- One name per thing: "partner token"; "return payout" (CP's display text may still say "refund").
- R4: "the sold facts never change; only status fields do".
- Contract v0.5: SEARCH-02 path becomes `/branches/{branchId}/rooms`.
- Stretch items (refresh-token reuse detection, Google sign-in) labelled as stretch, not Medium.
- If AI was used to write or edit, declare it as the course requires.

---

# Round 2 (second mock marking, 03:45)

The second marking gave high Distinction. What stopped HD: the data model still showed the old money design, plus timing holes in booking and money. The fixes are below. Diagrams and `entities-rationale.md` have been updated to match.

## 16. Data model matches the report

**Owners to check:** all. **Hole.** The ER diagram and `entities-rationale.md` still had `payout_email`, no payer ID, no provider keys and the old unique key on payouts. The report also said the rationale file "wins if they differ". **New design.** All three now describe one schema, and the "wins" sentence is gone.

## 17. Which change is newest: a version number, not a timestamp

**Owners to check:** S4 Dong, S5 Duc Anh. **CP**
- **Hole.** CP kept the notice with the newest `updatedAt`. PostgreSQL sets that time when a transaction *starts*, so a later change can carry an earlier time, and CP could throw away a cancellation.
- **New design.** `booking.version` goes up by 1 on every status change and every payout change, in the same statement. Notices carry it and CP keeps the highest. `updated_at` is for display only.

## 18. Status changes can't both win

**Owners to check:** S4 Dong, S5 Duc Anh.
- **Hole.** A receptionist's approval and a customer's cancellation could both save, leaving a confirmed booking with a refund on the way.
- **New design.** Every status change is one guarded update: `UPDATE … WHERE status IN (allowed)`. If it changes no row, the request lost and gets `409`. Allowed changes: pending→confirmed, pending→cancelled, confirmed→cancelled. A payout status changes only while it is pending.

## 19. Every booking takes the room lock

**Owners to check:** S4 Dong.
- **Hole.** "Hold still live → book directly" ran without the lock. If the hold ran out during the PayPal check, someone else could take the last room, so two bookings for one room.
- **New design.** Every booking insert takes the room's lock and checks the hold's expiry inside it, against the clock at that moment. The PayPal check happens before the lock, so no lock is held while waiting on the network.

## 20. A payment belongs to one quote

**Owners to check:** S4 Dong, S5 Duc Anh. **CP**
- **Hole.** We only matched amount, currency and payee, so one payment could book any quote with the same price, even once in each country's database. A payment with the wrong amount left money in the provider's account with no booking and no refund.
- **New design.** CP puts the quote ID in the PayPal order's `custom_id`, and PP checks it. Any payment captured into the provider's account ends in a booking or a refund. Wrong quote or amount: refund the captured amount and reply `422 QUOTE_MISMATCH`. Paid to someone else: `422 PAYMENT_NOT_VERIFIED`, because that money isn't the provider's to return.

## 21. Refund crash: PayPal's request ID

**Owners to check:** S5 Duc Anh.
- **Hole.** Suppose PayPal accepts a refund but we crash before saving PayPal's batch ID. The retry gets "duplicate" without the ID, so we can never check that refund's status.
- **New design.** Send our payout ID as the `PayPal-Request-Id` header. PayPal returns the original answer, batch ID included. To check in the sandbox (open item 6).

## 22. No foreign keys across modules

**Owners to check:** S2 Song An, S1 Huy.
- **Hole.** `room_discount.room_id` was a foreign key into `room_listing`, so archiving a room was blocked. Making it cascade would let Property delete Discount's rows.
- **New design.** Foreign keys only inside one module. Across modules: plain IDs. Discount removes its link when it hears "room archived". The same applies to `branch`, `discount_package`, `pms_subscription`, `provider_payment_account` and `provider_profile` pointing at the account.

## 23. Decline uses the cancel path

**Owners to check:** S4 Dong, S5 Duc Anh.
- **Hole.** The report said Decline used the same service as Cancel, but the diagram sent it to a different one. The customer has already paid, so a decline must refund.
- **New design.** One cancellation path for customer cancel, receptionist cancel, decline and retry payout. Who cancelled is recorded.

## 24. Room delete check counts live holds

**Owners to check:** S2 Song An, S4 Dong.
- **Hole.** The check ignored live holds, and a held room could still be booked after it was archived.
- **New design.** The check counts live holds too. If a room is archived between check and booking, BOOK-01 sees that and refunds. The report states this small window as accepted.

## 25. Company name change reaches search

**Owners to check:** S1 Huy, S3 Lam.
- **Hole.** The search column rebuilds when Profile changes, but the company name lives on the account (Auth).
- **New design.** Auth announces "company name changed" and Property listens and rebuilds. It's a downward event, so the module graph has one new dashed arrow.

## 26. Hosting: databases in our own Docker containers

**Owners to check:** S1 Huy, all.
- **Hole.** DEP-M02 says dockerize databases and caches. Render's managed PostgreSQL and Redis aren't our containers.
- **New design.** PostgreSQL 16 and Redis 7 images run as Render private services with disks. The nightly backup job is now needed, because self-run databases have no managed backups. The report also says plainly that the second instance, ShedLock, R2 and the same-connection events exist only for the backup stretch goal.

## 27. Notices go out right away

**Owners to check:** S5 Duc Anh, S4 Dong.
- **Hole.** PP-MONEY-M03 wants real-time cancellation notice, but notices only went out on a polling job with no stated interval.
- **New design.** Try to send right after the change commits. The job only retries failures.

## 28. Smaller fixes

- **Words and claims:**
  - The search example has five words, not four.
  - "Nine modules, one per feature group" is now an honest mapping. Auth covers two groups, and money is split from reservations so only Payment touches the provider's keys.
  - "A new country adds capacity" is removed; the shard table now compares routing and data movement.
- **Search:** city and country are required in SEARCH-01, so search reads one shard.
- **Customer list:** BOOK-05 reading both shards is justified (a customer can book in both countries; it's only a few calls).
- **Resilience:** Redis: login going down is now named as a limitation.
- **Standards:**
  - Logo is 256×256 WebP, room photos at most 1600 px, 5 MB upload limit (PP-PROFILE-M01).
  - Pending bookings are newest first, and workflow archive is a receptionist action (PP-ROOM-M02).
  - Two tabs refresh tokens one at a time (Web Locks), so reuse detection doesn't log people out.
- **Diagrams:**
  - Frontend container is now one website box, the same level as the backend container.
  - Undefined IDs removed. Google is labelled OAuth 2.0.
  - Booking diagram: added its interface, Search, the merchant ID and time zone calls, decline/retry/archive paths, and "first send right after commit".
  - Bookings and Property screens: added Decline, Retry payout, Confirmed (not Approved), a branch form, and the discount attached through the discounts feature.
- **Open items:** added the OR-semantics reading (item 9) for the lecturer.
- **Kept on purpose:**
  - Signed partner tokens (agreed with CP in D21; neither team holds a secret that lets it act as the other).
  - Booking→Payment split (only one module reads provider keys). The ARCH-D02 reading stays with the lecturer.
  - The `[TEAM: AI-use declaration]` line on the cover: the team decides, not me.

## 29. Search results carry no ratings (lecturer, 30 Nov)

**Owners to check:** S3 Lam, all. **CP**
- **What changed.** Dr. Tri Huynh confirmed that the ratings and comments in PP-SEARCH-S02 are for providers to see reviews of their own branches. CP doesn't need them from PP.
- **New design.**
  - SEARCH-01 drops `overallRating` and `reviewCount`; CP adds them from its own data.
  - EVENT-02 keeps them. Round 3 fix: PP-EVENT-S02 says the suggestion shows the overall rating, and the lecturer's reply was about search only.
  - Search no longer calls Rating, so a search never waits on CP. The Search → Rating arrow is gone from the module graph.
  - Rating stays for event ranking (RATING-02, cached 10 min) and the receptionist's stats page (RATING-01 with comments).
  - Open item 1 is closed.

## Round 3 (4 Dec, 04:30)

Instructor re-review, round 3. Each fix is the from-scratch best design, not a patch. Report, rationale doc and diagrams are updated.

## 30. BOOK-01: one answer per payment, decided under the lock

**Owners to check:** S4 Dong, Duc Anh. **CP**
- **Problem.** Round 2 checked "payout already exists?" before the lock. Two requests for the same payment could both pass that check, and a `custom_id` for another quote made a payout, so a payment could be refunded and then still used for its real quote.
- **New order.**
  1. Same request ID → return it, or `409 DUPLICATE_REQUEST_CONFLICT`.
  2. Check the payment with PayPal (no lock held). Not captured, or not paid to this provider → `422 PAYMENT_NOT_VERIFIED`. `custom_id` is another quote → `422 PAYMENT_NOT_VERIFIED`, no payout; the payment still belongs to its own quote.
  3. Take the room lock.
  4. Inside the lock: booking or payout already there for this payment → return it with its stored reply code. Quote already used by another payment → payout, `409`. Amount or currency wrong → payout, `422 QUOTE_MISMATCH`. Hold live → booking. Hold expired → recount; no room → payout, `409`.
- **CP must** resend BOOK-01 with the same request ID after a timeout (contract v0.5).

## 31. Payouts have their own version

**Owners to check:** Duc Anh. **CP**
- A payout can exist with no booking (paid, room gone), so it can't borrow the booking's version. `return_payout` gets `version` and `reply_code`. Payout notices carry the payout ID, its version and the booking ID if there is one. In the walk-through the booking stays at version 3 and the payout goes 1 → 2.

## 32. Event suggestions keep ratings

**Owners to check:** S3 Lam. **CP**
- Change 29 went too far. PP-EVENT-S02 says the event suggestion shows the overall rating, and the lecturer only ruled on search. EVENT-02 keeps `overallRating` and `reviewCount`. CP message item 6 fixed.

## 33. Search shows only providers who can take bookings

**Owners to check:** S3 Lam, S2 An, Duc Anh
- A provider with no verified PayPal keys can't be paid, so CP must not show them. Each room row gets two filter copies: `provider_category` (refreshed on "profile changed") and `provider_bookable` (set on Payment's new "payment account verified" event). Filtering stays one indexed query. Property now listens to Payment (dashed arrow).
- Starting price = cheapest room; with dates, the cheapest room that has a free room.

## 34. "Rooms in use" hook

**Owners to check:** S2 An, S4 Dong
- Renamed from "can this room be deleted?". It returns a number: the most rooms taken on any one night from today on, by pending or confirmed bookings plus live holds (rooms, not bookings: one 3-room booking counts 3). Delete needs 0. Lowering quantity needs the new quantity ≥ that number. Branch: edit name and address any time; delete only with no rooms; city fixed once it has rooms (their bookings live in that country's shard).

## 35. `country` table and phone numbers

**Owners to check:** S1 Huy, S2 An
- `country` holds only the countries we serve (code, name). Phone prefix gone: phones are checked with Google's libphonenumber and stored as E.164 (`+14155550123`), so registration and phone login compare the same text.
- Registration rules (REG-M01–M03) are written out in report 3.3, checked in the website and again in Auth.

## 36. Room add: check before upload

**Owners to check:** S2 An
- The backend checks every field and photo first, then uploads. If the database save still fails, it deletes the files it just uploaded. Invalid form → nothing in R2.

## 37. Lockout uses a sliding window

**Owners to check:** S1 Huy
- `login-fail` is now a Redis sorted set of failure times. Each failure drops entries older than 60 s and counts the rest. A fixed 60 s counter missed 4 failures at the end of one window plus 1 at the start of the next.

## 38. Open item 8 decided

**Owners to check:** S1 Huy
- Access token in memory only. Refresh token in an `httpOnly`, `Secure`, `SameSite=Strict` cookie. Profile row created on first save; the provider is hidden from search until it has a category and verified keys.

## 39. Module and interface fixes

**Owners to check:** all
- Controllers call their own module's service through an internal interface (BE-M03/M04), not the class.
- Provider name and joined date reach Search, Event and Booking through Profile's public profile. Booking → Profile added.
- Removed "Property asks Auth whether the provider exists": the token already proves it.
- ARCH-D02 list fixed: modules that call outside systems are Auth (email, Google), Payment (PayPal), Profile and Property (R2).
- Website: a feature uses another feature only through its public parts (hooks and services).

## 40. Smaller fixes

- Redis cache has no disk; it evicts old keys. Losing it only means asking CP again.
- Shard table: dropped the "routing an existing record" row; the text now says why country routing needs no lookup.
- Scalability advantage: each country's database carries only its own load, and one country's outage doesn't stop the other.
- STOMP: PP closes CP's connection every hour; CP reconnects with a fresh pass.
- Event city match: country + name, ignoring case and accents ("Montreal" finds "Montréal").
- Discount: percentage of the whole stay, rounded half-up to the cent once.
- Workflow lists defined: Pending (newest first), Confirmed, Cancelled, Past, Archived.
- Coverage table: `country` out of registration; Redis cache out of search.
- Diagrams use the names "PP Website" and "PP Backend"; Render's router drawn as a platform box; Payment's repository split by table.

## Round 4 (4 Dec, 04:45)

Instructor round 4: low HD. Six majors, all fixed below.

## 41. One rule for payout news

**Owners to check:** Duc Anh. **CP**
- Round 3 gave payouts their own version everywhere, which didn't match contract v0.4 (payout fields live inside the booking).
- **Now:** a payout that has a booking rides inside the booking snapshot, and every payout change raises the booking's version. Only a payout with no booking (BOOK-01 refused after payment) goes as the contract's `returnPayout`, with quote ID, payout reference and its own version. Walk-through 5.5 back to booking version 3 → 4.
- Squad model: CP's booking copy gets `pp_payout_ref` and `pp_payout_version`.

## 42. Use the contract's error codes

**Owners to check:** S4 Dong
- Rooms > guests: `422 QUANTITY_EXCEEDS_GUESTS` (was 400 VALIDATION_FAILED).
- Wrong amount: `422 PAYMENT_AMOUNT_MISMATCH` (was QUOTE_MISMATCH, which the contract keeps for re-sent details that don't match the quote).
- Same payment, another request ID: `409 PAYMENT_ALREADY_USED`.
- Notices retried with no limit is now listed as a v0.5 change (v0.4 says stop after 10).

## 43. Room delete and quantity cut: race closed

**Owners to check:** S2 An, S4 Dong
- Round 3 claimed BOOK-01 refunds a booking on a deleted room. Wrong: a live hold books without recounting.
- **Now:** the "rooms in use" hook runs Property's change under the room's lock. Booking takes the lock, counts, runs Property's delete or quantity cut if allowed, commits, then lets go. Quotes and bookings read the room's quantity and archived state inside the same lock. Not a cross-database transaction; the lock just puts them in order. The "accepted race" text is gone.

## 44. "Can take bookings" set reliably

**Owners to check:** S2 An, Duc Anh
- It was only set on "payment account verified", so a provider who verified keys before having a category or rooms never became bookable.
- **Now:** Property sets it when a room is created (asks Profile for the category and Payment whether keys are verified) and refreshes on both events. Property → Payment is a call now (solid arrow).

## 45. Discounts: eligibility and changes (PP-DISCOUNT-S02)

**Owners to check:** S2 An
- Eligibility decided at quote time from CP's membership. Quote copies package, percent and amounts, so changing or cancelling a package never touches existing quotes or bookings. Percent can't be edited: cancel and make a new package. Fixed "bookings name the package" (they reach it through the quote).

## 46. Front-end Property diagram redrawn

**Owners to check:** S2 An
- Same standard as the Bookings diagram: every component typed, every arrow says what and how, no "etc.".

## 47. Smaller fixes

- A failed payout with no booking shows in the Cancelled list with Retry payout.
- `return_payout` keeps the request ID and a content hash, so a retried BOOK-01 whose first answer was a payout is caught at step 1.
- PMS open item closed: PP-PMS-S02 is Ultimo; Medium (SRS 2.9.2) adds nothing.
- If PayPal rejects a repeated payout request instead of returning the first answer, PP marks it sent and flags it.
- Starting price = cheapest room, with or without dates; results sorted by the same price.
- Bookings diagram lists all five lists (Past was missing). Rationale: branch city fixed "once it has rooms".

## Round 5 (4 Dec, 04:55)

Instructor round 5: HD (82–86), no blockers. Two majors and nine minors, all fixed.

## 48. Repeated cancel requests (BOOK-03)

**Owners to check:** Duc Anh, S4 Dong
- The contract says the same cancel request ID gets the recorded result. PP stored nothing, so a retried cancel got `422 BOOKING_NOT_CANCELLABLE` after it had worked.
- **Now:** `booking` keeps CP's cancel request ID (unique where set) and a content hash. BOOK-03 checks them first: same ID and body → recorded result; same ID, different body → `409 DUPLICATE_REQUEST_CONFLICT`.

## 49. One version rule

**Owners to check:** Duc Anh. **CP**
- The version rises once per transaction that changes the booking or its payout's status. Saving PayPal's batch ID doesn't count. Walk-through: v2 confirmed, v3 cancelled + payout pending, v4 payout succeeded.
- A payout with no booking: its own version, same rule, and it carries on across retries (attempt 2 starts after attempt 1's last number). CP keeps the highest per payment reference (two payments can be returned for one quote, so the quote alone can't tell them apart).

## 50. Smaller fixes

- Payment offers "has verified PayPal keys?" to Property; added to the module table and the Payment component diagram.
- Contract v0.5 list fixed. Not new in v0.5: the SEARCH-02 path and EVENT-01's city + country, both already in v0.4. New: drop DISCOUNT-01's leftover overview row.
- Feature-coverage table now identical in the report and the rationale doc. Search and events list `provider_account` (company name).
- Search column no longer holds the city (it's a required filter, and a branch's city is fixed once it has rooms).
- Event suggestions only include providers that can take bookings.
- Website rule: features share hooks, services and exported components (the property form shows the discounts dropdown).
- A returned payment with no booking can be archived from the Cancelled list (`return_payout` gets an archive time).

## Round 6 (4 Dec, 05:05)

Instructor round 6: HD (85–88). One major, six minors, all fixed.

## 51. Contract v0.5 list completed

**Owners to check:** Duc Anh, S3 Lam. **CP**
- `payoutEmail` goes from the shared booking format too (BOOK-01 to 05), not just the BOOK-01 request.
- CP creates the event `requestId` and reuses it when it resends (v0.4 had PP create it).
- PP closes the event connection hourly (v0.4 kept it open past the token).
- `ProviderSummary` is split so SEARCH-01 drops ratings and EVENT-02 keeps them.
- Room name joins the full-text search fields.

## 52. Smaller fixes

- The receptionist can decline a pending booking at any time, even after check-in, so an unapproved booking never keeps the money.
- "Five tables" everywhere for the search column.
- Record of sale is a copy in the booking shards, not the main database.
- Rationale change log: replaced rows are marked "Superseded".
- Removed internal notes ("[CHECK]", "for owners to check") and aligned terms: instances, partner tokens, revocation list.
- Report appendix maps every PP SRS Medium requirement to its section; PP-LOGIN-M01, PP-SEARCH-M02, PP-RATING-M01 and PP-ROOM-M01 are tagged in the text.

## Round 7 (4 Dec, 05:15)

Instructor round 7: **clean at HD level** (82–86). No blockers or majors. Seven minors, all fixed.

## 53. Final tidy-up

- Bed-type codes match the contract (`BUNK_BED`, `SINGLE_TWIN_BED`, `DOUBLE_BED`). The search column is built from display labels, so "Single Bed Free WiFi Homestay" matches every word.
- Caching table: event ranking uses RATING-02 for missing ratings; the statistics page uses RATING-01.
- A BOOK-03 that loses the status race gets the contract's `422 BOOKING_NOT_CANCELLABLE`.
- Search reads provider name and logo; Event reads name, logo, category and joined date.
- v0.5 notice retries: no limit, gaps capped at 10 minutes.
- `returnPayout` payload lists `paymentReference`.
- Appendix: Simplex requirements are traced in `entities-rationale.md`.

---

## Decisions and docs to update after review

`decisions.md`: D04, D05, D19, D20, D21 (reasoning), D22 (self-run databases), D23, D27. `entities-rationale.md`: done in round 2. `stretch-goals.md`: S08, S09 dropped; S06 one-tab refresh. Contract: v0.5.

## Message to CP (send this morning)

> Hey CP team, a few small contract changes before we submit. We'll put them in v0.5.
>
> 1. **Events:** send the event request down the live connection you already have, not a POST. You make the `requestId` and reuse it if you resend. We reply on that same connection. We close it once an hour; just reconnect.
> 2. **Refunds:** drop `payoutEmail` everywhere. We refund the PayPal account that paid.
> 3. **PayPal order:** put our quote ID in `custom_id`.
> 4. **Booking retries:** if BOOK-01 times out, resend with the same request ID. Same answer, never a second booking.
> 5. **Notices:** keep the one with the highest `version`, not the latest `updatedAt`. A refund with no booking has its own `version`; keep the highest per `paymentReference`. We retry notices until you take them.
> 6. **Search:** no ratings in SEARCH-01 (per Dr. Tri). Event suggestions keep them.
>
> OK with you? Need a yes by 10:00.
