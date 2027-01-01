# Provider Portal: Decisions to Make

**Team:** Provider Portal (PP)
**Target level:** Medium
**Prepared:** 22 Nov 2026
**Status:** PP team decided 29 of 31 on 22 Nov 2026; D08 and D16 were agreed with CP on 28 Nov 2026, so all 31 are closed. Decided items marked "Decide with: CP" were sent to CP as final on 26 Nov 2026; CP follows them unless they raise a problem. Updates from the design review are marked 🔄 (4 Dec 2026); the contract changes they need are in v0.5.

Each item below has three parts:

- **What we're deciding:** the question in plain words.
- **Requirement source:** the requirement ID, document and page, with a close paraphrase. Check the PDF for exact wording.
- **Options:** each one's good and bad points.
- **Recommendation:** our suggested choice.

"Decide with" says who has to agree.

**Short names used:**

| Name | Meaning |
|---|---|
| CP | Customer Portal team |
| PP | Our team |
| API | The fixed list of requests one system can send to the other |
| Contract | The shared `api-contract` document |

---

## A. Money and Payments

### D01. Which two countries we serve

**What we're deciding:** The course says each squad picks two countries in its sub-region. This choice affects which currency we charge in and which payment provider works.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§1 Purpose** (Common Req p.2): Each squad gets a sub-region and must choose at least two countries in it where providers offer rooms.
> - **§1 Purpose** (PP SRS p.2): Each squad must select two countries to provide room booking services.

| Option | Good | Bad |
|---|---|---|
| Vietnam + another country | Matches the examples in the SRS (Hanoi, Saigon). Easy demo data for the team. | PayPal does not normally support Vietnamese dong, so prices would have to be in USD. |
| Two countries PayPal supports in local currency (e.g. Thailand + Malaysia, Singapore + Philippines) | Real local prices. Fewer currency questions. | Less familiar cities and demo data. |
| Any two countries, all prices in USD | Simplest. One currency everywhere. Membership ($100) and PMS ($200) are already in USD. | Prices look less realistic to a local customer. |

**Recommendation:** Vietnam plus one neighbour, with every price in USD. This keeps the SRS examples, avoids currency conversion, and works with any payment provider.

**✅ PP team decision (22 Nov 2026):** USA + Canada. All prices in USD, as recommended (PayPal also supports CAD if we later want local Canadian prices).

**Decide with:** CP

---

### D02. Which payment provider (test mode)

**What we're deciding:** Money moves twice:

1. **Collect:** the customer pays the provider when booking.
2. **Send back:** on cancellation, the provider sends the money back as a **separate new payment** to the customer. Using the original payment's "refund" button is not allowed.

Our own systems keep track of which return payment belongs to which booking, so we don't need any special matching feature from the payment provider. Both steps must happen in a third-party payment **test environment** (sandbox), with real statuses and failure reasons.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-MONEY-M01** (PP SRS p.9): Direct customer-to-provider payment through a third-party payment sandbox; CP sends the booking only after payment succeeds.
> - **PP-MONEY-M02** (PP SRS p.9): On cancelling a paid booking, the provider sends a separate sandbox payout/transfer from its payment account to the customer. It is not the original payment's refund operation. Balances and live banks not required.
> - **PP-MONEY-M03** (PP SRS p.9): Report the actual return-payment status (pending, failed, succeeded) and the payment provider's failure cause when available.
> - **CP-MONEY-M01** (CP SRS p.12): CP starts payment in a third-party gateway sandbox (Stripe or PayPal given as examples).
> - **CP-MONEY-M03** (CP SRS p.12): Says PP will "trigger a refund". The PP SRS is stricter (not a refund), so we follow PP and note this in the contract.

**The test every option must pass:**

| Step | What the provider needs | Why it's hard |
|---|---|---|
| Collect | We hold a merchant account at the provider | Easy. Every gateway does this. |
| Send back | **The customer holds an account at the provider that can receive money**, and the sandbox can simulate sending to it | Hard. With most gateways the customer is just a card or bank number for one payment, and the only way back is a refund. |

| Option | Collect | Send back | Good | Bad |
|---|---|---|---|---|
| **PayPal for both** | ✅ Sandbox checkout | ✅ "Payouts" sends to any PayPal email in the sandbox | Both steps are real sandbox payments with real statuses and failure reasons. One account setup, one set of keys. Customers only give an email, no bank details. | No Vietnamese dong in normal use, so prices are in USD. Payouts must be switched on for the test seller account. |
| VietQR (via SePay) to collect, PayPal to send back | ✅ SePay test mode fakes a QR scan and notifies our server | ✅ via PayPal | Local QR checkout in VND, which looks good for Vietnam. | Two gateways to build and explain. Only covers Vietnam, so the second country needs another way to pay. SePay must reach our server from the internet, which needs a tunnel on our local network. |
| Stripe to collect, PayPal to send back | ✅ Stripe test checkout, supports VND | ✅ via PayPal | Polished checkout. Supports VND. | Two gateways to build and explain. The assessor may ask why money collected in Stripe comes back through PayPal. |
| VietQR for both | ✅ | ❌ No sandbox for sending. The receptionist would transfer real money by hand, or we fake the status ourselves. | Very local. Customers know it. | Fails the "sandbox payout with real status and failure cause" evidence. Real money if done by hand. We'd store customers' bank account numbers. |
| Stripe for both | ✅ | ❌ Can only send to registered Stripe business accounts (Connect), or refund the card | Very good documentation. | Every customer must be registered as a Stripe business account. Too heavy. |
| VNPay for both | ✅ | ❌ Refund only, and limited in the test environment | Local. VND. | Can't send a new payment to the customer. |

**Recommendation:** PayPal for both. It's the only single provider that passes both steps in a sandbox. If the team really wants a local checkout, VietQR to collect plus PayPal to send back is the only mixed option that still meets every requirement, at the cost of a second integration.

**Test this week** (one person, about an afternoon):

1. Pay $10 from a test buyer to a test seller.
2. Send $10 back with Payouts.
3. Note the reference number of each step.

**✅ PP team decision (22 Nov 2026):** As recommended: PayPal for both collecting and sending money back.

**Decide with:** CP. They run the checkout, so both teams must agree on how the customer pays.

---

### D03. Who calculates the booking price

**What we're deciding:** PP sets the price per night. The **total** the customer pays is worked out from it: nights × price per night × number of rooms, minus any Premium discount. CP charges that total *before* PP sees the booking, so we need to decide who works it out and how PP knows it was right.

Example: $50 × 3 nights × 2 rooms = $300, minus 10% Premium = **$270**.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-DISCOUNT-S02** (PP SRS p.12): PP gets membership/order info from CP and provides the room-policy info needed for booking/payment. Teams document the calculation, eligibility timing and effect of policy changes on existing bookings.
> - **PP-MONEY-M01** (PP SRS p.9): PP accepts the successful payment reference, then reserves the booking for receptionist review.

In every option the booking request **includes the total charged**, and PP **saves** it with the PayPal reference.

| Option | How it works | Good | Bad |
|---|---|---|---|
| **A. PP gives a price quote** | CP asks PP for a quote. PP calculates $270, saves it as quote Q-123 and **holds the rooms for 15 minutes** (see D04), then returns it. CP charges $270 and sends the booking with Q-123 and the total. PP checks the amount paid equals the quote. | Formula written **once**, in the system that owns rooms and discounts. Price locked and rooms held during checkout, so neither a discount change nor another customer can spoil the payment. CP only shows and charges PP's number. Rounding is PP's alone. | One extra request before payment. One extra table (quotes). |
| **B. CP calculates, PP checks** | CP gets price per night and discount from PP (room details), calculates $270 and charges it. CP sends the booking with the total. PP recalculates and rejects if it doesn't match. | No extra request or table. CP has full control of its checkout. The formula is short. | Formula written **twice**: both teams must match exactly, including rounding, and the contract must spell it out. If the receptionist changes a discount during checkout, totals differ: PP rejects and must send the money back (D04). Rooms aren't held during checkout unless we add a separate "hold" request, which removes B's main advantage. |
| C. CP calculates, PP trusts it | Like B, but PP just saves CP's total without checking. | Least work. | A wrong total goes into the provider's account unnoticed. Weak against the SRS evidence that the selected discount is honoured. Not recommended. |

**Recommendation:** Option A (quote). Option B is a fair alternative if both teams prefer it. If we pick B, the contract must state the exact formula and rounding (e.g. round the final total to whole cents, half up). Option C is ruled out.

With A, the separate "get discount policy" request (DISCOUNT-01) is no longer needed. Room details can still show the discount for display.

**✅ PP team decision (22 Nov 2026):** As recommended: PP quote that also holds the rooms (option A).

**Decide with:** CP

---

### D04. Stopping customers paying for a room that's gone

**What we're deciding:** CP sends the booking only after payment succeeds. Without protection, two customers could be in checkout for the last room at the same time, both pay, and one has paid for nothing. How do we stop that, and what happens in the rare case it still occurs?

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-MONEY-M01** (PP SRS p.9): CP sends the booking order only after payment succeeds.
> - **PP-BOOK-S02** (PP SRS p.9): *Pending bookings* reserve rooms with no automatic expiry. A short checkout hold is a different thing: it is not a booking.
> - **BOOK-01** (API contract v0.2): Contract lists 'payment succeeds but reservation fails' as an open integration decision.

| Option | Good | Bad |
|---|---|---|
| **Hold the rooms for 15 minutes when the quote is made (D03 option A); booking only after payment** | The customer almost never pays for a room that's gone. A hold isn't a booking order, so the SRS order ("booking only after payment") is kept. No extra request: the quote *is* the hold. Expired holds simply stop counting, so no clean-up job is needed. | Abandoned checkouts block rooms for up to 15 minutes. We need a limit so one customer can't hold everything. |
| No hold; if the room is gone after payment, send the money back | Simplest. | Happens whenever two people book the last room at once. The customer sees "paid, then refunded". Poor experience. |
| Manual fix by the receptionist | No code. | Money stuck until someone notices. Looks bad in the demo. |

**Recommendation:** Hold the rooms when the quote is made.

- **Hold length:** 15 minutes. Agree with CP; PayPal checkout fits easily.
- **Limit:** a customer can have at most one active hold per room.
- **The booking:** it turns the hold into a pending booking. Pending bookings never expire (PP-BOOK-S02).
- **Rare fallback:** the customer pays after the hold expired and the room is gone, or a system error. PP sends the money back straight away, reusing the cancellation code, and replies "room not available" with the return-payment reference so CP can tell the customer exactly what happened.

**✅ PP team decision (22 Nov 2026):** As recommended: hold rooms for 15 minutes at quote time; money back only as the rare fallback.

**🔄 Update (4 Dec 2026, design review):** the hold stays; the fallback is now exact.

- **Where the money goes:** back to the PayPal account that paid. PayPal tells us that account when PP checks the payment. CP no longer sends a `payoutEmail`, so a typo can't send money to a stranger.
- **Which quote was paid:** CP puts our quote ID in the PayPal order's `custom_id`. A payment for a different quote gets `422 PAYMENT_NOT_VERIFIED` and no money back, because it still belongs to its own quote.
- **When the room is checked:** inside the room's lock, so two bookings can't both take the last room. An expired hold is not an automatic refund: PP counts again, and if a room is still free the booking goes ahead.
- **Room gone:** money back, and CP gets `409 ROOM_NOT_AVAILABLE` with the return-payout reference. **Wrong amount or currency:** money back, and `422 PAYMENT_AMOUNT_MISMATCH`.
- **How it is sent:** the payout is saved first and sent by the same payout job as cancellations. Its result reaches CP as a `returnPayout` notice (D20).

**Decide with:** CP

---

### D05. How PP finds out if the money-back payment worked

**What we're deciding:** After PP sends money back, PayPal takes a moment to confirm success or failure. PP has to learn the result and tell CP.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-MONEY-M03** (PP SRS p.9): Report actual booking and payout status to CP; distinguish pending, failed and successful payouts; report the payment provider's failure cause when available.

| Option | Good | Bad |
|---|---|---|
| **PP checks PayPal every minute until done** | Works on our own machines with no public web address. Simple. | Up to about a minute's delay. |
| PayPal calls PP when done | Instant. | PayPal needs to reach our server from the internet. Our demo machines are on a local network, so it won't work without extra tunnelling tools. |

**Recommendation:** PP checks every minute and stops once the payment is final (succeeded or failed).

**✅ PP team decision (22 Nov 2026):** PayPal webhook. We deploy on public servers (D22), so PayPal can call PP directly when a payout succeeds or fails. PP checks PayPal's signature on every notice before trusting it. Suggested safety net: if a payout is still pending after 10 minutes, PP asks PayPal once.

**🔄 Update (4 Dec 2026, design review):** **back to checking; no webhook.** Each provider sends payouts from its own PayPal app (its own keys), so a webhook would have to be registered in every provider's app. Instead the payout job, which already sends the payouts, asks PayPal for the status of each pending payout on every run until it succeeds or fails. It then saves the result and tells CP (D20). This still meets PP-MONEY-M03. The webhook stretch goal (S08) is dropped.

**Decide with:** PP only

**🔄 Update (31 Dec 2026, #161):** built. The payout job runs every 30 seconds, on one backend copy at a time: it sends saved refunds and asks PayPal about each one until it succeeds or fails.

---

### D06. Cancellation rules

**What we're deciding:** Who can cancel, up to when, and how much money goes back.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§2.6 intro** (PP SRS p.8): A customer or the receptionist may cancel; only the receptionist approves.
> - **PP-MONEY-M02** (PP SRS p.9): Cancelling a paid booking cancels the reservation and triggers the separate payout to the customer.

| Option | Good | Bad |
|---|---|---|
| **Full amount back, until the day before check-in, customer or receptionist** | Simple to build and explain. Easy to demo. | Not how real hotels work. |
| Partial amount depending on how close to check-in | More realistic. | Extra rules and tests for no marks. The SRS doesn't ask for it. |
| Receptionist can cancel any time, customer only while still pending | Protects the provider. | Confusing for customers. More states to show. |

**Recommendation:** Full amount back. The customer can cancel until the day before check-in, and the receptionist can cancel any time before check-in. We record who cancelled.

**✅ PP team decision (22 Nov 2026):** As recommended: full amount back. Customer can cancel until the day before check-in, receptionist any time before check-in. We record who cancelled.

**Decide with:** CP

---

### D07. Discount rules

**What we're deciding:** What kinds of discount packages exist, and what happens to existing bookings when a package changes.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-DISCOUNT-S01** (PP SRS p.12): Receptionist defines multiple discount packages and selects which applies to each room; it benefits Premium customers and lasts until the program is cancelled.
> - **PP-DISCOUNT-S02** (PP SRS p.12): Teams document calculation, eligibility timing and effect of changing/cancelling policies on existing bookings.

| Option | Good | Bad |
|---|---|---|
| **Percentage only; bookings keep the price they were quoted** | Simplest. No surprises for customers who already booked. | Can't do "$20 off". |
| Percentage or fixed amount | More flexible. | Two calculation paths and more tests, for no extra marks. |
| Existing bookings follow the new discount | Always "current". | Paid amounts would no longer match. Breaks payment checks. |

**Recommendation:** Percentage only. One package per room at a time. A booking keeps the price from its quote. Cancelling a package affects new quotes only.

**✅ PP team decision (22 Nov 2026):** As recommended: percentage only, locked at quote time.

**Decide with:** CP (they show the price)

---

## B. Search and Rooms

### D08. How branches appear in search

**What we're deciding:** A provider can have several branches (properties) in different cities (PP-ROOM-S01). The contract currently treats a provider as being in one city. Search by city and "top two in the event city" both need to know which branch is meant.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-ROOM-S01** (PP SRS p.6): A provider can create multiple branches; each branch is a property at an address whose city and country are in the squad's sub-region.
> - **PP-EVENT-S02** (PP SRS p.13): Return the two most highly rated providers in the city of the favourited event.

| Option | Good | Bad |
|---|---|---|
| **Each search result is one branch** (shows provider name and branch address) | Correct city every time. Rooms come from the right building. Event top-two is clear. | The same provider can appear twice if it has two branches in one city. |
| Each search result is one provider, with a list of its branches | Fewer rows. | Harder to show prices, rooms and availability per branch. CP's screen gets complicated. |

**Recommendation:** One result per branch. "Show rooms" asks for the rooms of that branch, not the whole provider.

**✅ Decision with CP (28 Nov 2026):** As recommended: one result per branch.

**Decide with:** CP

---

### D09. One shared list of fixed values

**What we're deciding:** Amenities, bed types, provider types, countries and cities must be spelled identically in both systems. They already disagree:

- **Room amenities (PP-ROOM-S06):** Free Wifi, Kitchen, Washing Machine, Pets Allowed.
- **Search services (PP-SEARCH-S01 and CP-SEARCH-S02):** Free WiFi, Private Bathroom, Air-conditioning, Facilities for Disabled Guests.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-ROOM-S06** (PP SRS p.7): Amenities: Free Wifi, Kitchen, Washing Machine, Pets Allowed. Provider categories: Resort, Hotel, Motel/Hostel, Home Stay.
> - **PP-SEARCH-S01** (PP SRS p.7): Services filter on at least 4 values, e.g. Free WiFi, Private Bathroom, Air-conditioning, Facilities for Disabled Guests.
> - **CP-SEARCH-S01** (CP SRS p.7): Room types: Bunk Bed, Single/Twin Bed, Double Bed.
> - **PP-ROOM-M01** (PP SRS p.7): Use the domain's fixed classifications, not a free-form tag list.

| Option | Good | Bad |
|---|---|---|
| **One fixed list in the contract, using short codes** (e.g. `FREE_WIFI`, `DOUBLE`, `HOTEL`) | No spelling mismatches. Display text can change freely. | Both teams must load the same list into their databases. |
| Free text typed by providers | Flexible. | "Wifi", "WiFi" and "Free Wi-Fi" won't match. Search breaks. The SRS says not to invent free-form tags (PP-ROOM-M01). |

**Recommendation:** One fixed list in the contract:

- **Amenities:** all 7 distinct values combined. Free WiFi appears in both lists, so it counts once.
- **Bed types:** Bunk, Single/Twin, Double.
- **Provider types:** Resort, Hotel, Motel/Hostel, Homestay.
- **Cities:** a fixed list per country, each with an ID, so an event in "Việt Trì" matches rooms in "Viet Tri".

**✅ PP team decision (22 Nov 2026):** As recommended: Shared codes in the contract.

**Decide with:** CP

---

### D10. How search filters combine

**What we're deciding:** The SRS says filters combine with "OR", but its own example behaves like "AND": "Single Bed Free WiFi Homestay" returns Homestays that have Single Bed *and* Free WiFi. We need one clear rule.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-SEARCH-M01** (PP SRS p.8): Multi-field full-text search combined with room and service filters using OR semantics. Example: searching 'Single Bed Free WiFi Homestay' returns all Homestay providers offering Single Bed and Free WiFi.

| Option | Good | Bad |
|---|---|---|
| **OR inside a group, AND between groups** (e.g. Hotel OR Resort, AND has WiFi) | Matches the SRS example. Matches how booking sites behave. | We have to explain why "OR" in the SRS isn't a plain OR. |
| Pure OR everywhere | Literal reading of the SRS. | Huge, useless result lists. Contradicts the SRS example. |
| Pure AND everywhere | Precise. | Selecting Hotel and Resort together returns nothing. |

**Recommendation:** OR inside a group, AND between groups. Typed words are matched against name, city, description, amenities and types. Write five worked examples into the contract so nobody argues later.

**✅ PP team decision (22 Nov 2026):** As recommended: OR inside group, AND between.

**Decide with:** CP

---

### D11. How "available rooms" is worked out

**What we're deciding:** A listing has a number of rooms (e.g. 5 Deluxe). How many are still free for the dates a customer picks?

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§2.4 intro** (PP SRS p.6): Teams define date/capacity rules and booking-related edit/delete restrictions.
> - **PP-BOOK-S02** (PP SRS p.9): Reserve the requested rooms while pending approval, with no automatic expiry; rooms ≤ adults + children.

**Rule:** Free rooms = total rooms − rooms already taken on any of those nights.

A room is "taken" by:
- a **pending** booking (waiting for the receptionist), or
- a **confirmed** booking, or
- a **checkout hold** that hasn't expired yet (the 15-minute hold from D04).

Cancelled and rejected bookings and expired holds don't count.

**Example:** 5 Deluxe rooms. One booking 10–12 Mar (2 rooms), one hold 11–13 Mar (1 room).
- Search 11–12 Mar → 5 − 2 − 1 = **2 free**.
- Search 12–14 Mar → 5 − 1 = **4 free** (the first guest leaves on the 12th, so that night is free).

| Option | Good | Bad |
|---|---|---|
| **Count overlapping bookings and holds (the rule above)** | Correct. Simple to explain. No extra tables. | Needs one careful date query. |
| Ignore dates, count all active bookings | Simplest. | A March booking blocks December. Wrong. |
| Keep a row for every room for every night | Fast to check. | Lots of rows to create and keep in step. Too much for us. |

**Recommendation:** The rule above. Two small details:
- **Leaving day is free.** Someone checking out on the 12th doesn't block someone checking in on the 12th.
- **Last room, two customers at once:** PP checks and creates the hold in one step while briefly locking that listing, so only one of them gets it.

**✅ PP team decision (22 Nov 2026):** As recommended: Quantity minus overlapping bookings and unexpired holds.

**🔄 PP team decision (15 Dec 2026, meeting recording about 17:00–23:15):**
A room listing also has one combined adult/child guest limit, `capacity`, per room.
Separate adult and child limits were considered; the team chose one integer instead.
It is required and greater than zero, with no default. `archived_room_listing` preserves
the same value. This supersedes the 4 Dec ERD/rationale's omission of a maximum guest
limit; it does not replace the inventory calculation above or the existing
`roomQuantity <= adults + children` rule.

**Contract impact:** The database migration adds storage and a positive-value constraint
only. It changes no endpoint, request, response or API validation behavior, so this PR
does not change the shared contract. The existing BOOK-00 contract §5.3a still requires
positive adults and room quantity, and non-negative children. Before the Booking/Property
features enforce capacity across Main and the booking shards, PP and CP must agree and
document the rule for multiple rooms and the validation/error behavior in the contract.
Adding a `capacity` field to CP responses, if wanted, also needs that agreement.

**Decide with:** PP only (tell CP the rule)

---

### D12. Loading more search results

**What we're deciding:** Results must load in chunks as the customer scrolls (PP-SEARCH-M02). How does CP ask for "the next chunk"?

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-SEARCH-M02** (PP SRS p.8): Lazy load matching providers; the team chooses the interaction and retrieval technique.

| Option | Good | Bad |
|---|---|---|
| **PP returns a "next page" token; CP sends it back** | CP doesn't care how PP pages. PP can change later without breaking CP. | Slightly more work for PP. |
| Page numbers (page 1, 2, 3) | Very easy. | Results can shift or repeat if new rooms are added mid-scroll. |

**Recommendation:** A "next page" token, 20 results per chunk, at most 50. Inside PP the token can simply hold the page number, which is the easy version.

**✅ PP team decision (22 Nov 2026):** As recommended: "Next page" token, 20 per chunk.

**Decide with:** CP

---

## C. Ratings and Reviews

### D13. How PP gets rating numbers

**What we're deciding:** CP owns all reviews and works out the averages. PP needs ratings in three places:

- every search result;
- picking the top two providers for an event;
- the provider's own statistics page.

The contract only lets PP ask for one provider at a time.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-RATING-S01** (PP SRS p.11): Retrieve and display CP's Overall statistics and comments; use partner-calculated results, don't recalculate in PP.
> - **PP-SEARCH-S02** (PP SRS p.8): Provider summaries returned to CP include rating.
> - **§2.7 intro** (PP SRS p.11): Rating displays need no real-time updates.
> - **BE-M08** (Common Req p.10): Use Redis caching; state what is cached, how it's accessed, and its expiry/invalidation.

| Option | Good | Bad |
|---|---|---|
| **PP asks CP for many providers at once, and keeps a copy for 10 minutes** | One request per search page instead of 20. Fast. Keeping a short-lived copy covers the course's caching requirement (BE-M08). The SRS says ratings don't need to be live. | Ratings can be up to 10 minutes old. |
| PP asks CP once per provider, every time | Always fresh. | 20 requests per search page. Slow. If CP is down, search breaks. |
| CP adds ratings to the results itself | PP never needs ratings for search. | PP still needs ratings for the event top-two, so we need option 1 anyway. |

**Recommendation:** Ask for many at once and keep the copy for 10 minutes. CP adds one new request: "give me average and count for these provider IDs". Keep the existing single-provider request for PP's detailed statistics page.

**✅ PP team decision (22 Nov 2026):** As recommended: Ask for many at once, keep 10 min.

**🔄 Update (4 Dec 2026, design review):** search no longer needs ratings (D14), so PP asks for them in two places only: ranking the event top two and the provider's statistics page. Both are kept for 10 minutes.

**Decide with:** CP

---

### D14. Review comments in search results

**What we're deciding:** PP-SEARCH-S02 mentions returning "comments" in search. Comments belong to CP.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-SEARCH-S02** (PP SRS p.8): Return provider summaries/details incl. quantity, icon, services, rating, comments and room types; don't disclose unrelated private account data.

| Option | Good | Bad |
|---|---|---|
| **Drop comments from PP's search results** | No pointless round trip (CP → PP → CP). Less data. | We need to explain this in the contract. |
| PP fetches comments from CP and sends them back to CP | Literal reading of the SRS. | Wasteful. Slower. Two copies of the same data. |

**Recommendation:** Drop them. CP already has the comments and shows them itself. Note the reason in the contract.

**✅ PP team decision (22 Nov 2026):** As recommended: Drop.

**🔄 Update (30 Nov 2026):** the lecturer confirmed search results need **no ratings either**. The ratings and comments in PP-SEARCH-S02 are for providers to see reviews of their own branches. CP adds its own ratings to its results. So SEARCH-01 carries no ratings (contract v0.5); event suggestions keep them (PP-EVENT-S02).

**Decide with:** CP

---

### D15. Checking if a customer may write a review

**What we're deciding:** A customer may review a provider from the first day of a booked stay. PP holds the bookings. How does CP check?

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-BOOK-S01** (PP SRS p.9): Supply provider and booking-period info needed to establish review eligibility.
> - **§2.7 intro** (PP SRS p.11): A customer may review from the first day of the booked stay, using PP's booking eligibility info.

| Option | Good | Bad |
|---|---|---|
| **CP asks PP for the customer's bookings (filtered by provider) and checks itself** | One request covers both this and CP's "my bookings" page. CP owns reviews, so the rule lives with CP. | CP must code the rule: confirmed and check-in date reached. |
| A dedicated "is this customer eligible?" request (current REVIEW-01) | Very clear. | An extra request that only does one thing. CP still needs a booking list anyway. |

**Recommendation:** The booking list. Add a request for a customer's bookings that CP can filter by provider. Remove REVIEW-01. Rule: the booking is confirmed and today (in the property's time zone) is on or after check-in.

**✅ PP team decision (22 Nov 2026):** As recommended: Use booking list; remove REVIEW-01.

**Decide with:** CP

---

### D16. Rating statistics: what exactly CP returns

**What we're deciding:** CP stores the reviews. PP shows the provider a stats page built from numbers CP sends. Both sides must agree on what those numbers mean.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-RATING-S01** (PP SRS p.11): Show CP's Overall statistics for the provider. Overall is entered on its own 1–5 scale and has no preset options.
> - **PP-RATING-M01** (PP SRS p.11): Show Service, Friendliness and Room stats plus count/percentage per preset option; star groups 1–2, 3, 4–5 with two options each; customers pick zero, one or both. PP must use CP's results, not compute them.
> - **CP-RATING-M03** (CP SRS): CP calculates the stats, e.g. "60% of customers chose 'The food is delicious'".
> - **§2.7 intro** (PP SRS p.11): Teams define statistical measures and percentage denominators.

**How a review works (from the SRS):**
- **Overall:** 1–5 stars, typed in by the customer on its own. It is *not* the average of the other three. No ready-made comments.
- **Service, Friendliness, Room:** 1–5 stars each. Based on the stars, the customer sees two ready-made comments for that group (1–2★, 3★ or 4–5★) and can tick none, one or both.

Example comments for **Room** (CP picks the real wording):

| Stars given | Comment A | Comment B |
|---|---|---|
| 1–2★ | "Dirty bathroom" | "Noisy" |
| 3★ | "Okay for the price" | "Small room" |
| 4–5★ | "Very clean" | "Great view" |

**What PP shows:** average stars for Overall, Service, Friendliness and Room, plus, for each ready-made comment, how many people ticked it and what percentage that is.

**Rules to agree**

| Question | Choices | Pick |
|---|---|---|
| Decimals on averages | 1 or 2 | **1**, rounded half up (3.75 → 3.8) |
| Decimals on percentages | whole number or 1 decimal | **Whole number** (2 of 3 → 67%) |
| Percentage is out of… | all reviews, or only reviews that could see that comment | **Only reviews that could see it** (see example below) |
| Comment text | CP sends an ID only, or ID + text | **ID + text**, so PP can display it |
| Extra for Overall | average only, or average + how many 1★…5★ | **Average + counts.** Cheap, nicer page. |
| Deleted reviews | count them or not | **Don't count** |
| Which reviews count | per branch, or whole provider | **Whole provider**, all branches together (matches D08) |
| No data | send 0, or send "nothing" (null) | **Null**, so PP shows "No ratings yet" instead of a fake 0.0 |

**Worked example:** a provider has 5 reviews (plus 1 deleted one that doesn't count).

| Review | Overall | Service | Friendliness | Room | Room comments ticked |
|---|---|---|---|---|---|
| R1 | 5 | 5 | 4 | 5 | "Very clean", "Great view" |
| R2 | 4 | 4 | 5 | 4 | "Very clean" |
| R3 | 3 | 3 | 3 | 2 | "Dirty bathroom" |
| R4 | 5 | 5 | 5 | 5 | none |
| R5 | 2 | 1 | 2 | 2 | "Dirty bathroom", "Noisy" |
| ~~R6~~ | ~~1~~ | ~~1~~ | ~~1~~ | ~~1~~ | deleted, ignored |

What CP sends, and PP shows:
- **Averages:** Overall 3.8 · Service 3.6 · Friendliness 3.8 · Room 3.6. (If R6 counted, Overall would wrongly drop to 3.3.)
- **Overall counts:** 5★ ×2, 4★ ×1, 3★ ×1, 2★ ×1, 1★ ×0.
- **Room comments:**

| Group | Reviews in group | Comment | Ticked | % |
|---|---|---|---|---|
| 4–5★ | 3 (R1, R2, R4) | "Very clean" | 2 | 67% |
| | | "Great view" | 1 | 33% |
| 3★ | 0 | "Okay for the price" | 0 | — (no data) |
| | | "Small room" | 0 | — (no data) |
| 1–2★ | 2 (R3, R5) | "Dirty bathroom" | 2 | 100% |
| | | "Noisy" | 1 | 50% |

Things this example shows:
- **Why "out of reviews that could see it":** "Very clean" is 2 of 3 = 67%. Out of all 5 reviews it would be 40%, which looks worse than it is, because R3 and R5 never saw that comment.
- **Percentages in one group can add up past 100%:** the 1–2★ group shows 100% + 50%, because a customer can tick both. That's correct, not a bug.
- **Empty group:** nobody gave Room 3★, so there's nothing to divide by. CP sends null and PP shows "—", not 0% and not an error.
- **Ticking nothing still counts:** R4 is in the 4–5★ group (3 reviews) even though it ticked no comments.

Suggested shape for one subcategory (exact names go in the contract):

```json
{
  "subcategory": "ROOM",
  "average": 3.6,
  "reviewCount": 5,
  "groups": [
    { "starGroup": "4-5", "reviewCount": 3, "options": [
      { "id": "room-clean", "label": "Very clean", "count": 2, "percent": 67 },
      { "id": "room-view",  "label": "Great view", "count": 1, "percent": 33 } ] },
    { "starGroup": "3", "reviewCount": 0, "options": [
      { "id": "room-ok",    "label": "Okay for the price", "count": 0, "percent": null },
      { "id": "room-small", "label": "Small room",         "count": 0, "percent": null } ] }
  ]
}
```

**✅ Decision with CP (28 Nov 2026):** As recommended: each option's percentage is out of the reviews in that option's star group. Added to the contract on 4 Dec (api-contract PR #10).

**Decide with:** CP

---

## D. Bookings

### D17. How CP shows "my bookings"

**What we're deciding:** CP must show bookings in three groups: Pending and Active, Not Reviewed, Past. PP owns the bookings.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **CP-BOOK-S02 (2nd)** (CP SRS p.11): CP shows bookings in three groups: Pending and Active, Not Reviewed, Past.

| Option | Good | Bad |
|---|---|---|
| **CP asks PP for the customer's booking list when needed** | Always correct. One source of truth. | CP depends on PP being up for that page. |
| CP keeps its own copy, updated by PP's notifications | Works if PP is down. | Two copies can drift apart. Extra code on CP. |

**Recommendation:** CP asks PP when needed. This is the same request as in D15.

**✅ PP team decision (22 Nov 2026):** As recommended: CP asks PP when needed.

**Decide with:** CP

---

### D18. What a booking looks like when shared

**What we're deciding:** CP gets booking details in three places:

- the reply when a booking is made;
- when it looks a booking up;
- when PP notifies it of a change.

Right now each uses a different set of fields, and none include what CP needs for the confirmation email (provider name, room name, address, amount).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-MONEY-S01** (PP SRS p.9): Notify CP when a room is booked or cancelled and return the outcomes CP needs for its confirmation email.
> - **PP-MONEY-M03** (PP SRS p.9): Preserve the original payment and return-payout references after cancellation.

| Option | Good | Bad |
|---|---|---|
| **One shared "booking details" shape used everywhere** | Learn it once. Fewer bugs. Has everything for the email. | Slightly larger messages. |
| Different shapes per request (current draft) | Each is minimal. | Missing fields. Three shapes to keep in sync. |

**Recommendation:** One shape: booking ID, status, who cancelled, provider name, branch address, room name, dates, rooms, guests, amount paid, discount, payment reference, money-back status and reference, failure reason, and last updated.

**✅ PP team decision (22 Nov 2026):** As recommended: One shared shape.

**🔄 Update (4 Dec 2026, design review):** two fields change in v0.5. `payoutEmail` is removed (money goes back to the account that paid, D04). `version` replaces "last updated" as the way to order changes (D20).

**Decide with:** CP

---

### D19. Sending the same booking twice

**What we're deciding:** If CP's request times out, CP will retry. PP must not create two bookings or accept one payment twice.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§1 Purpose** (Common Req p.2): Teams document unspecified details, including failure behaviour, in design and API contract.
> - **BOOK-01 / BOOK-04** (API contract v0.2): Requests carry a unique requestId; duplicate notifications must not cause duplicate processing.

| Option | Good | Bad |
|---|---|---|
| **Database blocks duplicate request IDs and duplicate payment references** | The database guarantees it, even under heavy load. Little code. | We need to decide what to reply to a duplicate. |
| PP checks in code before saving | Flexible. | Two requests at the same moment can both pass the check. |

**Recommendation:** Let the database block duplicates. Same request sent again → reply with the original booking. Same request ID with different details → reject with "conflict".

**✅ PP team decision (22 Nov 2026):** As recommended: Database blocks them.

**🔄 Update (4 Dec 2026, design review):** the same rule now covers every request that moves money.

- **BOOK-01:** if CP times out, it resends with the same request ID. Same ID and same details → the stored answer. Same ID, different details → `409 DUPLICATE_REQUEST_CONFLICT`. This also holds when the first try ended in money back, so a resend never pays out twice.
- **One payment, one booking:** a payment already used → the stored answer for the same request, otherwise `409 PAYMENT_ALREADY_USED`.
- **Cancel (BOOK-03):** the booking stores CP's cancel request ID (unique across both countries' databases). A resend gets the same result; different details → `409`.
- These checks run inside the room's lock where it matters, so two copies of one request can't both get through.

**Decide with:** CP (they need to know to reuse the request ID on retry)

---

### D20. How PP tells CP about booking changes

**What we're deciding:** When the receptionist approves or cancels, or a money-back payment finishes, PP calls CP. What if CP is down at that moment?

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-MONEY-M03** (PP SRS p.9): Report actual confirmation/cancellation and payout status to CP for display and real-time cancellation notification.
> - **BOOK-04** (API contract v0.2): Delivery/retry mechanism for notifications still to be agreed.

| Option | Good | Bad |
|---|---|---|
| **PP saves each message first, then keeps retrying until CP says "got it"** | No lost messages, even if CP restarts during the demo. | A small extra table and a background retry job. |
| Send once and hope | Simplest. | One network hiccup and the customer never sees the cancellation. Risky in a live demo. |

**Recommendation:** Save, then retry with growing gaps (10s, 30s, 1 min… up to 10 tries). Every message carries a unique ID so CP can ignore repeats.

**✅ PP team decision (22 Nov 2026):** As recommended: Save, then retry.

**🔄 Update (4 Dec 2026, design review):** two changes.

- **Never give up.** Gaps grow 10 s, 30 s, 1 min, 2 min, 5 min, then every 10 min, with no limit. After 10 failures the team is told, and PP keeps trying. CP records the payout status of a refused booking only from our notices, so a dropped notice would leave it wrong for good. CP also learns of a receptionist's decline or cancellation only when the notice arrives. (CP's cached booking list is cleared by each notice and expires after 10 minutes.) Each notice is first sent right after the change is saved, so CP normally hears within a second.
- **Order by `version`, not time.** Each notice carries the full booking and its `version`. The version goes up once per saved change to the booking or its payout status. CP keeps the highest and ignores older ones, so a late "confirmed" can't undo a "cancelled". A payout with no booking (D04) has its own version; CP keeps the highest per payment reference.
- Both are in contract v0.5.

**🔄 Update (21 Dec 2026, built in #144):** the sender checks for due notices every second instead of sending inside the save, so CP still hears within about a second. Both backend copies run it; the copy that takes a notice holds it for 5 minutes, so the other skips it and the notice sender does not need ShedLock. If a copy stops right after CP accepts, the notice is sent again and CP ignores the repeat by its ID.

**🔄 Update (30 Dec 2026, built in #217):** if CP answers 401 or 403, our key or pass is wrong and waiting won't fix it, so the team is told at the first refusal instead of after 10 failures. It warns when refusals start, not on every try. PP keeps trying with the same gaps.

**Decide with:** CP

---

## E. Connecting the Two Systems

### D21. How each system proves who it is

**What we're deciding:** The course requires that only the real partner system can use our requests (INT-M03). How does PP know a request really came from CP, and the other way round?

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **INT-M03** (Common Req p.14): Authenticate and authorise partner API access; allow only the trusted partner and reject untrusted systems.

| Option | Good | Bad |
|---|---|---|
| **Each system signs a short-lived pass with its own secret key; the other side checks it with a matching public key** | Strong. Nothing secret is shared between teams. Passes expire in about a minute, so a stolen one is quickly useless. Uses the same token library we already need for login. | About a day to set up and test on both sides. |
| A shared password sent with every request | Fastest to build. | Never expires. If leaked, it works forever. Weak to defend in the interview. |
| A "login endpoint" for systems that hands out passes | Common in industry. | Each team builds and runs one more endpoint for the other. |

**Recommendation:** Signed short-lived passes. Each pass says who sent it, who it's for, what it's allowed to do, and when it expires. The live notification connection (D23) uses the same pass.

**✅ PP team decision (22 Nov 2026):** As recommended: Signed short-lived passes.

**🔄 Update (4 Dec 2026, design review):** clearer reason, one addition.

- **Why passes and not a shared password:** INT-M03 only asks that nobody but the partner gets in, and a shared password per direction would meet it. We keep signed passes because both teams agreed them, and because neither team then holds a secret that would let it act as the other.
- **The live connection (D23):** CP's pass is checked when CP connects. PP closes the connection after an hour and CP reconnects with a fresh pass, so a connection never lives long past its pass check.

**Decide with:** CP

---

### D22. Secure connections between our machines

**What we're deciding:** The contract says all traffic uses HTTPS (encrypted). Our machines are on a local network without real web addresses, so normal free certificates won't work.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§7.1** (API contract v0.2): Contract proposes HTTPS for all service-to-service traffic.
> - **DEP-M01** (Common Req p.13): Subsystems run on separate networked machines and talk over the network.

| Option | Good | Bad |
|---|---|---|
| **A small front-door server (e.g. Caddy or Nginx) with our own certificate on each machine** | Encrypted. Can be shown in the demo. One setup per machine. | Each machine must be told to trust our certificate. |
| Plain HTTP on the local network, HTTPS only "in theory" | No setup. | Contradicts our own contract. Easy for the assessor to challenge. |

**Recommendation:** Front-door server with our own certificate, set up in Docker alongside the apps. If time runs out, plain HTTP inside the network is the fallback, and we say so honestly in the contract.

**✅ PP team decision (22 Nov 2026):** Deploy on public servers with real web addresses. The front-door server (e.g. Caddy) gets free, trusted certificates automatically, so no machine has to be told to trust our own certificate. This also makes the PayPal webhook in D05 possible.

**🔄 Update (29 Nov 2026): we host on Render.** Every part of PP runs as its own Docker service on Render. Render gives each public service a web address with free, trusted HTTPS that renews itself, and spreads requests across the backend's instances. So we no longer run our own front-door server (Caddy): Render's built-in router does that job. PayPal can still reach our webhook (D05) because the backend has a public HTTPS address. Still to check with Dr. Tri: do separate Render services count as separate machines for DEP-M01? See A17.

**🔄 Update (4 Dec 2026, design review):**

- **Render is fine for DEP-M01** (confirmed 4 Dec): each Render service counts as its own machine. The open question above is closed.
- **No webhook any more** (D05), so nothing outside needs to call PP except CP.
- **We run our own databases** as private Docker services on Render: three PostgreSQL 16 (main, bookings USA, bookings Canada) and two Redis 7 (logins, with a disk; cache, without). Only the website and backend are public. Self-run databases have no automatic backups, so a nightly job copies all three PostgreSQL databases to Cloudflare R2.

**🔄 Update (19 Dec 2026): we move to our own rented servers (D32).** Render is replaced by a rented server (VPS). It runs a front-door server (Caddy) that gets free, trusted HTTPS certificates by itself, which is the 22 Nov choice above. Lam and Duc Anh handle deployment together.

**Decide with:** CP

---

### D23. Live event recommendations

**What we're deciding:** When a Premium customer saves a favourite event, CP tells PP the event and city. PP must answer with the top two providers through a live connection, not a normal request (PP-EVENT-M01). We need to decide who runs the connection and how messages are matched.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-EVENT-M01** (PP SRS p.14): Respond to CP through a real-time socket message with the two most highly rated providers in the event's city.
> - **ARCH-D05** (Common Req p.4): Diagrams name the communication channel: REST, Socket or Kafka.

| Option | Good | Bad |
|---|---|---|
| **CP sends a normal request; PP replies "accepted" with a request ID, then pushes the answer over a live connection that PP runs (current draft)** | Follows the SRS wording most literally. Works with Spring's official live-connection tool (WebSocket with STOMP messaging). | Two channels. Each message carries the request ID so CP can match it (simple). |
| CP sends the event over the live connection and PP replies to that exact message | One channel. | Needs Socket.IO's "reply to this message" feature, and Spring has no official Socket.IO support (see A11 in entities-architecture.md). |
| CP runs the live connection; PP connects to it | CP already runs live updates for its own website. | PP has to keep a connection open to CP. Ownership is muddled. |

**Recommendation:** Option 1. PP runs the connection using Spring's WebSocket with STOMP, and CP connects with its pass (D21) using a STOMP client. PP sends no customer details. CP decides which customers see the notification.

**✅ PP team decision (22 Nov 2026):** As recommended: Normal request, then push over STOMP; PP runs connection.

**🔄 Update (4 Dec 2026, design review):** **one channel now.** CP sends the event request on the STOMP connection it already has with PP (`/app/events.recommendation-requests`), and PP replies to CP's own queue on that same connection (`/user/queue/event.recommendations`). This is option 2 without Socket.IO: STOMP does it with Spring's official tools.

- **Why:** we run two backend copies. With a normal request, the copy that got the request might not be the one holding CP's connection, so it couldn't push the answer. Replying on the connection the request came in on always works.
- **Request ID:** CP creates it and reuses it if it resends after a reconnect. A resend is worked out again, so the answer can differ if a rating changed in between.
- **Connection:** PP closes it every hour; CP reconnects with a fresh pass (D21).
- In contract v0.5.

**Decide with:** CP

---

### D24. Top-two rules for events

**What we're deciding:** Edge cases when picking "the two most highly rated providers in the event's city".

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-EVENT-S02** (PP SRS p.13): Two most highly rated providers in the event's city; for each: price per night, logo URL, type, name, overall rating.

| Question | Recommendation |
|---|---|
| Tie in rating | The provider with more reviews wins. If still tied, the older provider wins. |
| Fewer than two providers in the city | Send what we have (0, 1 or 2). CP shows "no suggestions yet" when there are none. |
| Providers with no reviews | Rank them last. Use them only to fill an empty slot. |
| "Price per night" | Cheapest room at that branch |
| Provider vs branch | Per branch in that city (see D08) |

**✅ PP team decision (22 Nov 2026):** As recommended: Tie → more reviews; send 0–2.

**Decide with:** CP

---

### D25. Membership check (keep or remove MEMBER-01)

**What we're deciding:** The contract has PP calling CP to check whether a customer is Premium. CP already sends the membership with the quote and booking, and CP owns membership.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-DISCOUNT-S02** (PP SRS p.12): Obtain relevant customer membership/order info from CP.
> - **§2.6 intro** (PP SRS p.8): CP supplies customer, membership and selected-room details.

| Option | Good | Bad |
|---|---|---|
| **Remove the check; trust what CP sends** | CP is the owner and is already proven by its signed pass (D21), so asking again proves nothing new. One fewer request. | We must explain this reasoning in the contract. |
| Keep the check | Looks "extra safe". | An extra network call on every quote. If CP is down, bookings fail. |

**Recommendation:** Remove it, and write the reason in the contract. The "don't trust IDs in the request" warning applies to website users, not to the partner system proving itself.

**✅ PP team decision (22 Nov 2026):** As recommended: Remove MEMBER-01.

**Decide with:** CP

---

### D26. Error replies

**What we're deciding:** One standard shape for "something went wrong" and an agreed list of error names.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **CP-MONEY-M01** (CP SRS p.12): Failed transactions are reported to the user with the exact error cause.
> - **PP-REG Medium evidence** (PP SRS p.3): Invalid values are rejected with clear feedback in the UI and in direct backend requests.

| Option | Good | Bad |
|---|---|---|
| **Fixed error names plus a list of which fields were wrong** | CP can show clear messages (required by the Medium validation rules). Easy to test. | We need to agree on the list now. |
| Free-text messages only | Fast. | CP can't react reliably. Messages vary. |

**Recommendation:** Fixed names. PP's starting list:

| Error name | Meaning |
|---|---|
| `VALIDATION_FAILED` | Something in the request is missing or wrong (with a list of the fields) |
| `ROOM_NOT_AVAILABLE` | Not enough free rooms for those dates |
| `QUANTITY_EXCEEDS_GUESTS` | More rooms requested than adults + children |
| `QUOTE_EXPIRED` | The price quote is older than 15 minutes |
| `QUOTE_MISMATCH` | Booking details supplied again do not match the saved quote (HTTP 422) |
| `PAYMENT_NOT_VERIFIED` | PP can't confirm the payment with PayPal |
| `PAYMENT_AMOUNT_MISMATCH` | Amount paid doesn't match the quote |
| `PAYMENT_ALREADY_USED` | That payment is already attached to a booking |
| `BOOKING_NOT_CANCELLABLE` | Too late, or already cancelled |
| `DUPLICATE_REQUEST_CONFLICT` | Same request ID sent with different details |

**✅ PP team decision (22 Nov 2026):** As recommended: Fixed error names.

**Decide with:** CP

---

## F. Our Own Design

### D27. How we split booking data (required "sharding")

**What we're deciding:** Medium requires us to split our main data, bookings, across separate database parts and only search the relevant part (BE-M07). What do we split by?

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **BE-M07** (Common Req p.10): Shard Primary Resource data and run queries against the relevant shards.
> - **§2.6 title** (PP SRS p.8): Reservations are PP's Primary Resource.

| Option | Good | Bad |
|---|---|---|
| **By branch country** | Two countries means two parts, which is easy to explain. Search by city only touches one part. The receptionist's lists only touch their country. | A customer's bookings across both countries need two lookups (only two, so acceptable). |
| By customer | A customer's bookings sit together. | The receptionist's lists and inventory checks touch every part. Bad for our main users. |
| By provider | A provider's data sits together. | Uneven: big providers make one part much larger. Search by city touches many parts. |

**Recommendation:** By branch country. This is also a good concrete example for the Milestone 1 "advantages and limitations" question.

**✅ PP team decision (22 Nov 2026):** As recommended: By branch country.

**🔄 Update (4 Dec 2026, design review):** same choice, stronger reason. All bookings and holds of one room must sit in the same database part, so PP can count free rooms and save a new hold under one lock. That rules out splitting by customer. Between provider and country, country wins because the request already names the branch, so no lookup table is needed. Booking IDs start with `US-` or `CA-`, so a later call with only the ID goes straight to the right part. The receptionist's list reads only the countries where that provider has branches. A customer's own bookings (BOOK-05) are the only lookup that reads both parts, and it reads them at the same time.

**Decide with:** PP only

---

### D28. What we keep a short-term copy of

**What we're deciding:** Medium requires caching: keeping short-lived copies of data to avoid repeating work (BE-M08). We need to say what, for how long, and when to throw it away.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **BE-M08** (Common Req p.10): Redis caching to cut repeated retrieval/computation; identify cached data, access path, and expiry/invalidation.

| What | How long | Thrown away when |
|---|---|---|
| Ratings from CP (D13) | 10 minutes | Time runs out |
| Search results for the same filters | 1 minute | Any room or booking change in that city |
| Fixed lists (D09) | Until restart | Never changes at runtime |

**Recommendation:** Start with ratings only. That one is clearly justified. Add search caching only if search is visibly slow.

**✅ PP team decision (22 Nov 2026):** As recommended: Ratings only to start.

**🔄 Update (27 Dec 2026, ticket #182):** search results are now cached too, with the rules in the table: 1 minute, and cleared for the whole city when a room or booking there changes.

**Decide with:** PP only

---

### D29. Dates and time zones

**What we're deciding:** Check-in, check-out and "first day of stay" depend on whose clock we use.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§2.7 intro** (PP SRS p.11): Review allowed from the first day of the booked stay.
> - **§1 Purpose** (Common Req p.2): Teams document unspecified implementation details in design and contract.

| Option | Good | Bad |
|---|---|---|
| **Stay dates are plain dates in the property's local time; everything else is stored in universal time** | "Check-in 10 Dec" means 10 Dec at the hotel, which is what everyone expects. Review eligibility is correct. | Each branch must store its time zone. |
| Everything in universal time | One rule. | A 9pm booking in Vancouver is already the next day in universal time. Confusing, and the US and Canada span several time zones. |

**Recommendation:** Property-local dates for stays, universal time for everything else.

**✅ PP team decision (22 Nov 2026):** As recommended: Property-local stay dates.

**Decide with:** CP

---

## G. Process

### D30. Contract version and deadline

**What we're deciding:** The contract was due Friday 20 Nov, 18:00. Version 0.2 is dated that day. All the changes above will alter it.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **TW-S06** (Common Req p.7): Document every API supplied to the partner (endpoint, protocol, description, request/response) in a separate repo by Friday of Week N−2.
> - **TW-M01** (Common Req p.8): At Medium, document JSON request/response structures with field data types.

| Option | Good | Bad |
|---|---|---|
| **Keep v0.2 as submitted; publish v0.3 with a change list** | Shows on-time submission and a clear history. Assessors like visible change tracking. | None. |
| Overwrite v0.2 | Tidier. | Hides what was submitted on time. Risky for marks. |

**Recommendation:** v0.3 with a change list. Also fill in the team leads and record "Frontend: Medium".

**✅ PP team decision (22 Nov 2026):** As recommended: Publish v0.3 with change list.

**🔄 Update (4 Dec 2026):** v0.4 was published on 2 Dec with all five slices. The design review changes (D04, D14, D18, D19, D20, D21, D23) go into v0.5, asked of CP on 4 Dec. Each version keeps its change list.

**Decide with:** CP

---

### D31. Shared property system with another squad (PMS)

**What we're deciding:** PP-PMS-S01 (a basic-level requirement) needs the provider's $200/year subscription. Its evidence also mentions "matches the two-squad contract". It's unclear whether Medium needs a real partner squad.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-PMS-S01** (PP SRS p.13): Support the $200 annual PMS subscription via the selected payment integration; persist and show status and period on the profile. Evidence: unentitled access rejected; shared fields/operations match the two-squad contract.
> - **PP-PMS-S02** (PP SRS p.13): Cross-platform operations only while subscribed (listed under Ultimo).

| Option | Good | Bad |
|---|---|---|
| **Ask the lecturer this week** | No guessing. | Must wait for an answer. |
| Build the subscription only, skip the partner squad | Less work. | Might lose marks if a partner squad is expected. |
| Find a partner squad now | Safe either way. | Lots of extra coordination. |

**Recommendation:** Ask the lecturer now. Build the $200 subscription payment either way. It reuses the PayPal setup from D02.

**✅ PP team decision (22 Nov 2026):** As recommended: Ask lecturer.

**🔄 Update (4 Dec 2026): closed.** PP-PMS-S02 (PMS access for a partner squad) is an Ultimo requirement (SRS 2.9.3), and 2.9.2 adds no Medium feature, so no partner squad is needed. We keep the $200 subscription. If partner access is ever needed, one "subscription active?" check in Payment covers it.

**Decide with:** Lecturer

---

### D32. Render or our own rented servers

**What we're deciding:** keep PP on Render, or move to our own rented servers (VPS) with Caddy in front. Caddy is a small front-door program that handles HTTPS and checks who's calling. Ticket #135.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **DEP-M01** (Common Req p.13): Subsystems run on separate networked machines and talk over the network.
> - **DEP-M02** (Common Req p.13): The system is deployed with Docker.

| Option | Good | Bad |
|---|---|---|
| Stay on Render | Already approved by Dr. Tri (4 Dec). Restarts and HTTPS handled for us. | Each part is set up as its own service; less control. We still set up our own database backups (D22). |
| **Our own rented servers** | Runs our Docker compose file as it is. Full control. Direct HTTPS between PP and CP with Caddy, no VPN. | We look after the servers: updates, backups, restarts. |

**✅ PP team decision (19 Dec 2026):** move to our own rented servers. **Lam and Duc Anh handle deployment together.** PP runs on **one server**. That meets DEP-M01: its example puts one team's frontend and backend on one machine, and the other team's on another. CP runs on its own machine. The provider, cost and go-live date are in [deployment-strategy.md](research/deployment-strategy.md) (#129).

**Decide with:** PP team

---

## Summary of Recommendations

| # | Decision | Recommendation | Decide with | PP team decision |
|---|---|---|---|---|
| D01 | Countries | Vietnam + neighbour, USD prices | CP | ✅ USA + Canada, USD prices |
| D02 | Payment provider | PayPal for both collect and send back (test this week) | CP | ✅ As recommended |
| D03 | Who calculates price | PP quote that also holds rooms (A); CP calculates + PP checks (B) is the fallback | CP | ✅ As recommended |
| D04 | Paid but room gone | Hold rooms 15 min at quote; money back only as rare fallback | CP | ✅ As recommended. 🔄 4 Dec: money back to the payer's account; checked inside the room lock |
| D05 | Money-back status | PP checks PayPal every minute | PP | ✅ Webhook (public deploy, see D22). 🔄 4 Dec: back to checking; payout job asks PayPal |
| D06 | Cancellation | Full refund until day before check-in | CP | ✅ As recommended |
| D07 | Discounts | Percentage only, locked at quote | CP | ✅ As recommended |
| D08 | Branches in search | One result per branch | CP | ✅ As recommended (28 Nov) |
| D09 | Fixed lists | Shared codes in the contract | CP | ✅ As recommended |
| D10 | Filters | OR inside group, AND between | CP | ✅ As recommended |
| D11 | Availability | Quantity minus overlapping bookings and unexpired holds | PP | ✅ As recommended |
| D12 | Loading more | "Next page" token, 20 per chunk | CP | ✅ As recommended |
| D13 | Ratings for PP | Ask for many at once, keep 10 min | CP | ✅ As recommended |
| D14 | Comments in search | Drop | CP | ✅ As recommended. 🔄 30 Nov: no ratings in search either |
| D15 | Review check | Use booking list; remove REVIEW-01 | CP | ✅ As recommended |
| D16 | Rating stats rules | 1 decimal; % of reviews that saw the comment; send text | CP | ✅ As recommended (28 Nov) |
| D17 | My bookings | CP asks PP when needed | CP | ✅ As recommended |
| D18 | Booking shape | One shared shape | CP | ✅ As recommended |
| D19 | Duplicates | Database blocks them | CP | ✅ As recommended. 🔄 4 Dec: also covers cancel and money-back resends |
| D20 | Change notices | Save, then retry | CP | ✅ As recommended. 🔄 4 Dec: no retry limit; order by `version` |
| D21 | System identity | Signed short-lived passes | CP | ✅ As recommended. 🔄 4 Dec: live connection closed hourly |
| D22 | Encryption | Front-door server with own certificate | CP | ✅ Public servers, free trusted certificates. 🔄 29 Nov: hosted on Render, whose router gives HTTPS; no own front-door server. 🔄 4 Dec: Render confirmed; own databases on Render with nightly backup. 🔄 19 Dec: own rented servers with Caddy (D32) |
| D23 | Live events | Normal request, then push over STOMP; PP runs connection | CP | ✅ As recommended. 🔄 4 Dec: request and reply both on the STOMP connection |
| D24 | Top-two rules | Tie → more reviews; send 0–2 | CP | ✅ As recommended |
| D25 | Membership check | Remove MEMBER-01 | CP | ✅ As recommended |
| D26 | Errors | Fixed error names | CP | ✅ As recommended |
| D27 | Data split | By branch country | PP | ✅ As recommended |
| D28 | Short-term copies | Ratings only to start | PP | ✅ As recommended |
| D29 | Dates | Property-local stay dates | CP | ✅ As recommended |
| D30 | Contract | Publish v0.3 with change list | CP | ✅ As recommended. 🔄 v0.4 out 2 Dec; v0.5 asked 4 Dec |
| D31 | PMS | Ask lecturer | Lecturer | ✅ As recommended. 🔄 4 Dec: closed, partner squad is Ultimo only |
| D32 | Hosting | Own rented servers or Render | PP | ✅ Own rented servers, Lam and Duc Anh deploy (19 Dec) |

## Sources

- PayPal currency codes: <https://developer.paypal.com/api/rest/reference/currency-codes/>
- PayPal limited-release currencies (where VND appears): <https://developer.paypal.com/limited-release/presentment-currency/reference/presentment-currency-codes>
- PayPal webhooks and signature check: <https://developer.paypal.com/api/rest/webhooks/>
- PayPal Payouts setup and sandbox: <https://developer.paypal.com/payouts/use-payouts/set-up> and <https://developer.paypal.com/docs/payouts/standard/integrate-api>
- Stripe payouts only to registered business accounts: <https://docs.stripe.com/connect/payouts> and <https://docs.stripe.com/connect/separate-charges-and-transfers>
- VNPay test-environment refund limits: <https://vnpay.js.org/en/refund>
- SePay test mode (VietQR, simulated incoming transfers): <https://developer.sepay.vn/en/tien-ich-khac/test-mode> and <https://developer.sepay.vn/en/tien-ich-khac/test-mode/mo-phong-giao-dich>
- VietQR API test callback: <https://api.vietqr.vn/en/v1/vietqr-payment-apis/calling-the-api-test-callback>
- Socket.IO acknowledgements and timeouts: <https://socket.io/docs/v4/server-api> and <https://socket.io/docs/v4/changelog/4.6.0>
- Course documents: `CommonRequirements_v1.0.pdf`, `ProviderPortalSRS_v1.0.pdf`, `CustomerPortalSRS_v1.0.pdf`, `api-contract` v0.2

## Open Questions

- Confirm USA + Canada is inside our assigned sub-region (D01).
- PayPal sandbox checks (D02, D04, D05): whether Payouts is enabled on a fresh sandbox business account; how to read a provider's merchant ID from their keys; that PP can read a payment made by CP's checkout; that Payouts honours `PayPal-Request-Id`. Report open item 6, S5 in Milestone 2.
- CP's yes to contract v0.5 (D30).
- ~~The lecturer's answer on PMS scope (D31).~~ Closed 4 Dec: Ultimo only.
- ~~Whether Render services count as separate machines (D22).~~ Closed 4 Dec: Render is fine.
