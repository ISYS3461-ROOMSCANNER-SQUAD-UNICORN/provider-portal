# API Contract vs Our Decisions

**Compared:** `api-contract` repo, `main` at `9d7b66d` (v0.3 "CP proposals added", merged 23 Nov 2026) against [decisions.md](decisions.md).
**Prepared:** 26 Nov 2026
**Use:** the to-do list for ticket #43 (API contract update). Section numbers (§) refer to the contract's README.

**Summary:**
- 10 direct conflicts, where the contract says something different from our decision.
- 9 gaps, where the contract says "must be agreed" and we have already decided.
- 10 CP proposals that match our decisions and can be accepted as they are.
- 8 mistakes inside the contract itself.
- 2 items still open on our side (D08, D16).

---

## 1. Direct Conflicts (contract must change)

- **Countries and currency (D01).** Every example uses Vietnam, Hanoi, VND and `+84` phone numbers:
  - Money example (§3.2), SEARCH-01/02/03, BOOK-00, BOOK-01, EVENT-01/02.
  - Change to USA/Canada cities, `USD` amounts with 2 decimals (e.g. `120.00`), and US/Canadian phone numbers.
  - §3.2 also says amounts are "in currency units" with rounding "to be agreed". Fix: amounts in dollars with 2 decimals (cents). PP does all rounding inside the quote (D03), so CP never rounds.
- **Review comments in search (D14).**
  - CP **added** `comments` (3 recent reviews) and `reviewCount` to SEARCH-01 (§5.1) and RATING-02 (§5.9a), quoting PP-SEARCH-S02.
  - We decided to **drop** comments from search: CP already owns them, so sending them CP → PP → CP is a wasted round trip.
  - ⚠️ CP's reading matches the SRS wording literally. If we keep dropping them, the contract must say why, or a marker may count it as missing. Worth one more look before we push back.
- **Review eligibility (D15).**
  - REVIEW-01 (§5.8) is still in the contract.
  - We decided CP checks eligibility from the booking list (BOOK-05) and REVIEW-01 is removed.
- **Membership check (D25).**
  - MEMBER-01 (§5.11) is still in the contract, and BOOK-00 says "PP verifies membership through MEMBER-01" (§5.3a).
  - We decided to remove MEMBER-01: PP trusts the membership tier CP sends, because CP proves who it is with its pass (D21).
  - Fix: BOOK-00 takes a `membershipTier` field; delete MEMBER-01 and its reference.
- **My bookings (D17).**
  - BOOK-05 says CP **keeps a local copy** of bookings, updated by BOOK-04, and uses BOOK-05 only to re-sync (§5.5a).
  - We decided CP asks PP whenever it needs bookings, and PP keeps the only copy.
  - Fix: remove the "local copy" sentence.
- **One booking format (D18).** The contract has four different booking shapes:
  - BOOK-01 response;
  - BOOK-02 response;
  - BOOK-05 ("BOOK-02 plus four fields");
  - BOOK-04 notification.

  We decided on one shared `BookingDetail` used everywhere. It should hold:
  - `providerName`, branch address, `roomName`;
  - `totalPaid`, `discount`;
  - `cancelledBy`;
  - the payout email.
- **Top-two tie-break (D24).**
  - CP: higher rating → more reviews → **lower price**.
  - Ours: higher rating → more reviews → **older provider**.
  - Small difference, but pick one. Either is fine; CP's version is easier for customers to understand.
- **Discounts (D03, D07).**
  - DISCOUNT-01 (§5.10) is still in the contract, and BOOK-00 says it uses "any Premium discount from DISCOUNT-01".
  - We decided the quote (BOOK-00) replaces DISCOUNT-01: PP works out the discount, percentage only, locked at quote time.
  - Fix: delete DISCOUNT-01, or keep it for display only and say "CP must not calculate prices from it". Also drop `discountType` and `eligibleMembership`.
- **Quote expires after payment (D04).**
  - BOOK-00 says "pending decision" (§5.3a), and BOOK-01 still has its "Important integration decision" box (§5.4).
  - We decided: if the room is gone after payment, PP sends the money back automatically and replies `409 ROOM_NOT_AVAILABLE` with the payout reference.
  - Fix: write this rule in both places and remove the box.
- **Fixed lists use codes (D09).**
  - §3.6 uses display strings as values ("case-sensitive exact strings"), e.g. `Free WiFi`, `Motel/Hostel`.
  - We decided on shared codes (e.g. `FREE_WIFI`, `MOTEL_HOSTEL`), with each side showing its own labels.
  - CP's merged list of services is good. Keep the list, switch to codes.

## 2. Gaps (contract says "to be agreed"; we have decided)

- **Duplicate bookings (D19).** `requestId` exists, but no rule says what a repeat does. Add these rules:
  - same `requestId` and same body → PP returns the original booking;
  - same `requestId` with a different body → `409`;
  - the database blocks a duplicate `requestId` or `paymentReference`.
- **Booking update retries (D20).** BOOK-04 says "delivery/retry mechanism must be agreed" (§5.7). Add these rules:
  - PP saves each notice first, then retries at 10 s, 30 s, 1 min, 2 min, 5 min, then every 10 min, with no limit (D20, 4 Dec). Only a 200 reply counts; after 10 failures the team is told;
  - `eventId` is unique, so CP ignores repeats.
- **Partner passes (D21).** §3.3 says "token format, signing, expiry … must be agreed". Write in:
  - signed short-lived passes that state who sent them, who they're for, what they allow and when they expire;
  - the live connection (EVENT-02) uses the same pass.
- **HTTPS (D22).** §7.1 says "HTTPS for all traffic" but not how. Add: both portals run on public servers with real web addresses and free trusted certificates.
- **Live connection details (D23).** CP's proposal matches ours: PP runs it, and the `requestId` is copied into the message. Still missing:
  - the technology (Spring WebSocket with STOMP);
  - the connection address;
  - the topic name;
  - how CP signs in (its pass);
  - reconnecting.
- **Error names (D26).** §3.5 has one example code and says "agree before implementation". Add:
  - the fixed list of error names;
  - a `details[]` array for field-level validation errors.
- **Paging (D12).** `cursor` and `limit` exist, but no default or maximum is stated. Add: 20 per page (D12), and `nextCursor` is `null` on the last page.
- **Dates (D29).** §3.2 says dates are `YYYY-MM-DD` but doesn't say whose calendar. Add: check-in and check-out are the property's local dates, with no time zone. Timestamps stay in UTC.
- **Cancelling (D06).**
  - CP's proposal (§5.6): customers may cancel only before the check-in date. This matches ours.
  - Still missing: the receptionist may cancel any time before check-in, the customer always gets the full amount back, and every booking records **who cancelled** (`cancelledBy`).

## 3. CP Proposals That Match Us (accept as written)

- **PayPal sandbox** for collecting payment, with `payoutEmail` for sending money back (§5.4, D02).
- **BOOK-00 price quote** with a 15-minute room hold, `quoteId` and `total` (§5.3a, D03/D04). Only the open points listed in section 1 need fixing.
- **Held rooms** don't count as available (§5.3a, D11).
- **Filters:** "any of" inside one group, "all of" between groups (§5.1, D10).
- **RATING-02**, ratings for many providers in one request (§5.9a, D13). PP keeps each answer for 10 minutes; that's our side only.
- **BOOK-05 booking list** exists (§5.5a, D15/D17). Only the "local copy" sentence needs changing.
- **Customer contact fields** on BOOK-01 (email, phone, country of residence).
- **Event top two:** send 0, 1 or 2, and providers with no reviews rank last (§5.13, D24).
- **Return payout states:** `PENDING`, `SUCCEEDED`, `FAILED` (§6.5).
- **Room details:** `description`, `branchAddress` and `city` added to room details (§5.3).

## 4. Mistakes Inside the Contract

- **Version history (§12)** has no v0.3 row. Since the header already says v0.3 (CP proposals), our update should be **v0.4**, with a change list (D30).
- **Names that don't match the §3.6 lists:**
  - "Air Conditioning" in the SEARCH-02 example vs `Air-conditioning` in §3.6;
  - "Hostel" in the EVENT-02 example vs `Motel/Hostel`.
- **SEARCH-03's example** is missing the three fields CP just added (`description`, `branchAddress`, `city`).
- **RATING-02** has two "Related Requirements" lines.
- **BOOK-01 asks for data the quote already holds** (`providerId`, `roomId`, dates, quantities, `discountPolicyId`). If the two don't match, which one wins? Fix: PP uses the quote's values and rejects a mismatch with `422`. Better still, BOOK-01 only needs `quoteId` plus the payment and contact fields.
- **BOOK-01 still says** "Pending reservations do not automatically expire" (§5.4 rule 8). That's fine for bookings, but the quote hold *does* expire. Say so to avoid confusion.
- **Unused fields to cut** (from our executive summary):
  - `searchUrl` in EVENT-01/02. CP builds its own search link.
  - The separate `EventProvider` shape. Reuse the search summary instead.
  - `PENDING` and `FAILED` payment states in §6.4. PP only ever receives captured payments.
- **Loose types (TW-M01):** RATING-01 `subcategories` is a bare `object` and `comments` is `object[]`. Give them named types.

## 5. Still Open on Our Side

- **D08: branches in search** (due 28 Nov). The contract is still one row per provider:
  - `city` sits on the provider;
  - SEARCH-02 is `/providers/{providerId}/rooms`.
  - Our proposal is one row per branch plus `/branches/{branchId}/rooms`. Whichever we choose changes SEARCH-01, SEARCH-02, EVENT-02 and BOOK-00.
- **D16: rating stats** (due 28 Nov). CP proposes:
  - percentage = reviews that picked the option ÷ reviews that **rated that subcategory**;
  - reviewer name shown as the first 2 letters of the email + `***`.

  Our draft divides by reviews **in that star group**. These give different numbers, so decide which one. The masked name is fine.
