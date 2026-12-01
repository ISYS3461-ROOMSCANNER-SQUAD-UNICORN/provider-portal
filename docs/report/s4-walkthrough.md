# S4 Booking: Quote → Pay → Book → Approve

This trace supports M1-P02; table explanations are in [s4-data.md](s4-data.md). Example: a Premium customer requests one New York room, 10–12 Dec 2026, two adults. Two nights at $120 less 10% gives **$216 USD**.

**Working references (not yet final):** Booking [#96](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/provider-portal/pull/96) (`ad1850a`), Bookings [#98](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/provider-portal/pull/98) (`410c915`), container drafts #99/#86, API #2 (`0ae18a7`) and S5 API #3. Container Caddy paths await the Render update in #92. This trace follows Render routing, retains existing box names, and leaves website endpoint suffixes unspecified.

1. **First click — CP → PP, BOOK-00 [REST, HTTPS/JSON].** The customer continues to checkout. CP sends customer/membership, room, dates and guest quantities to `POST /partner/v1/bookings/quote`. Render routes to **Backend Instance 1 (Primary)**; **Booking Partner Controller → Booking Internal Interface → Quote and Hold Service** handles the authorized request.

2. **Read quote inputs.** Quote and Hold Service calls **Property** to read `room_listing`, `branch` and `city` in **Main database** for price and country; **Discount** reads `room_discount`/`discount_package` in Main database. **Payment Service Interface → Payment Service → Payment Repository** reads `provider_payment_account` in Main database for the payee merchant ID. These are Java calls.

3. **Hold the rooms.** **Quote and Hold Service → Booking Repository → Booking Shard Router → Booking database: USA**, because the branch is in the USA (Canada uses **Booking database: Canada**). Under a per-room transaction lock, read overlapping `booking` rows and live `price_quote` holds for `[checkIn, checkOut)`, then save the locked price in `price_quote`, with `expires_at = now + 15 minutes`. BOOK-00 returns `201` with the `US-` quote ID, expiry, total and payee; pending bookings never automatically expire.

4. **CP → PayPal [REST, HTTPS/JSON; D02].** CP creates and captures the sandbox checkout for exactly $216 to that merchant. **PayPal Sandbox** returns the capture reference. PayPal APIs have no PP endpoint ID.

5. **CP → PP, BOOK-01 [REST, HTTPS/JSON].** CP sends `POST /partner/v1/bookings` with `quoteId`, stable `requestId`, capture/order references, contact details and payout email.

6. **Backup answers this request (S04).** If instance 1 has failed its health check, Render routes step 5 to **Backend Instance 2 (Backup)**. **Booking Partner Controller → Booking Internal Interface → Booking Service → Booking Repository → Booking Shard Router** reads the `US-` quote from `price_quote` in Booking database: USA and checks `booking` for an existing request result before expiry/consumption checks. Both copies share the stores.

7. **PP → PayPal: verify before saving [REST, HTTPS/JSON; BOOK-01 rule 1].** **Booking Service → Payment Service Interface → Payment Service → PayPal Gateway → PayPal Sandbox** verifies the capture, payee, amount and currency against the quote. This checks the existing charge; PayPal APIs have no PP endpoint ID.

8. **Create once.** Through **Booking Repository → Booking Shard Router**, Booking Service rechecks inventory under the room lock and atomically marks `price_quote.consumed_at` and inserts `booking` in Booking database: USA. Store the locked amounts, contact/name snapshots and `PENDING` status. BOOK-01 returns `201 BookingDetail`, with API status `PENDING_RECEPTIONIST` and payment status `CAPTURED`; CP shows “Awaiting provider approval”.

9. **CP retries BOOK-01 [REST, HTTPS/JSON; D19].** If the reply was lost, the same `requestId` and content returns `200` with the existing booking from `booking`, even if the quote has since expired. Unique quote/request/payment references prevent another booking, charge or payout. Changed content with that ID returns `409 DUPLICATE_REQUEST_CONFLICT`.

10. **Receptionist opens the pending list.** **Pages → BookingsPage → BookingWorkflowLists → useBookingLists → bookingService → HTTP utility → Backend** sends an authorized website request under `/api/v1` [REST, HTTPS/JSON]. **Booking Website Controller → Booking Internal Interface → Booking Service → Booking Repository → Booking Shard Router** reads `booking` in the relevant country store. Auth checks the token blacklist in **Redis: login**; **Shared state · state/** holds the returned frontend query cache. Pending entries appear newest first.

11. **Approve and save.** **BookingDetail → BookingActions → useBookingActions → bookingService → HTTP utility → Backend** sends the approval [REST, HTTPS/JSON, `/api/v1/...`]. **Booking Website Controller → Booking Internal Interface → Booking Service → Booking Repository → Booking Shard Router** checks provider ownership and, in one USA-shard transaction, changes `booking.status` to `CONFIRMED`, sets `decided_at` and inserts `outgoing_message` (`BOOKING_CONFIRMED`). The hook refreshes the cache; the UI shows Approved.

12. **Prepare the notice.** **Booking Jobs** acquires its lease in `shedlock` in Main database, then starts **Booking Notice Sender**. Through Booking Repository and Booking Shard Router, the sender reads the saved `outgoing_message` in the USA shard; scheduled notice scans cover both country stores.

13. **PP → CP, BOOK-04 [REST, HTTPS/JSON].** Booking Notice Sender posts the saved `eventId` and confirmed `BookingDetail` to `POST /partner/v1/booking-outcomes` (proposed `eventType: BOOKING_CONFIRMED`). CP acknowledges `200` after accepting it. **Final writes:** Booking Repository sets `outgoing_message.sent_at` in Booking database: USA; Booking Jobs then releases its `shedlock` lease in Main database. On failure, retain the notice and retry the same ID/payload up to ten attempts, then retain it for team follow-up; delivery is not guaranteed while CP stays unavailable (D20).

14. **Failure branch at step 3.** If no room is available, BOOK-00 returns `409 ROOM_NOT_AVAILABLE`. CP shows “Not enough rooms for these dates”. No new hold, charge or payout occurs (D26).

Sources: [rationale](../entities-rationale.md) §§2–5, 7; [decisions](../decisions.md) D02–D04, D11, D19–D20, D26–D27; [stretch goals](../stretch-goals.md) S04; CommonRequirements M1-P02. Reconcile draft diagrams/contracts before submission.
