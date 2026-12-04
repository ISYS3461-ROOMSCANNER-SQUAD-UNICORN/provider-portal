# RoomScanner Provider Portal: Executive Summary

**Team:** Provider Portal (PP)
**Target level:** Medium across all requirement groups
**Prepared:** 22 Nov 2026
**Sources:** `CommonRequirements_v1.0.pdf`, `ProviderPortalSRS_v1.0.pdf`, `CustomerPortalSRS_v1.0.pdf`, `api-contracts/api-contract/README.md` (v0.2)

## What the Assignment Asks

Our squad builds RoomScanner, a room-booking platform for two countries in our assigned sub-region. It is split into two separately built and separately deployed subsystems:

- **Customer Portal (CP):** search, booking, payment, reviews and Premium events.
- **Provider Portal (PP), our subsystem:** registration and login, branches and rooms, authoritative search, reservations with receptionist approval and sandbox payouts, discounts, and the PMS subscription.

Each feature group has Simplex, Medium and Ultimo levels. At Medium we add:

- a modular monolith backend with sharding and Redis;
- modular frontend components;
- Docker deployment across multiple machines;
- real authenticated REST calls (plus one socket message) between PP and CP, all agreed in a typed API contract repo.

We deliver in two milestones:

1. **Design, due 4 Dec 2026:** data model, C4 diagrams, quality trade-offs and the API contract.
2. **Working system, due 13 Jan 2027:** deployed and demoed.

The GitHub board, stand-up minutes and contribution records are graded throughout.

## What We Need to Resolve as a Team

[decisions.md](decisions.md) gives each item below in full, with its options, trade-offs and our recommendation.

**Status (22 Nov 2026):** the PP team decided 29 of 31 items. D08 (branches in search) and D16 (rating stats) are still pending. Items shared with CP were sent to them as final on 26 Nov 2026. D08 and D16 are due 28 Nov 2026.

[entities-architecture.md](entities-architecture.md) covers the data model and system design: the starting entity list, entity decisions and architecture decisions.

[team-workflow.md](team-workflow.md) explains how we work day to day: board stages, branches, pull requests, bugs, blockers and splitting big features.

[entities-rationale.md](entities-rationale.md) is the source of truth for the data model: why each table and field exists, what it buys and what it costs.

[team-agenda.md](team-agenda.md) is the agenda for the Milestone 1 handoff session.

[stretch-goals.md](stretch-goals.md) lists small step-ups beyond Medium that are worth considering once Medium is safe, and the Ultimo items we deliberately skip.

### Blocking (decide first)

- **Two service countries.** ✅ USA + Canada, all prices in USD. This also gives us two shards: one for the US, one for Canada.
- **Payment provider.** We recommend the PayPal sandbox:
  - The Orders API captures payment into the provider's account.
  - The Payouts API sends the customer's money back on cancellation, as the separate payout that PP-MONEY-M02 requires.
  - Stripe would need every customer set up as a Connect account.
  - PayPal supports both USD and CAD, so currency is no longer a blocker.
  - Before M1, confirm that Payouts is enabled on our sandbox business account.
- **Pricing ownership.** We propose that PP owns pricing through a new `POST /bookings/quote` endpoint:
  - It returns `quoteId`, the total, the discount breakdown and the payee.
  - CP pays exactly that total, and BOOK-01 references the `quoteId`.
  - This replaces DISCOUNT-01 and fixes the discount rounding and timing questions.
- **Branches in the contract.** Providers have many branches in different cities (PP-ROOM-S01), but the contract gives each provider one city.
  - Search results should be branch-level summaries carrying `providerId` and `branchId`.
  - SEARCH-02 should become `/branches/{branchId}/rooms`.
- **Stopping customers paying for a room that's gone.** We propose the price quote also holds the rooms for 15 minutes during checkout. In the rare case the room is still gone after payment, PP starts a return payout automatically and responds with `409 ROOM_NOT_AVAILABLE` plus a payout reference.

### Contract changes to agree with CP

- **Rating data in bulk.** PP needs ratings for search results and the event top-two ranking. We propose a CP endpoint `POST /providers/ratings:batch`, with PP caching the results in Redis on a TTL (this also covers BE-M08).
- **Drop review comments from PP search results.** Comments are CP-owned data.
- **Booking list endpoint.** Add `GET /customers/{id}/bookings?providerId=`. CP needs it for its three booking groups, and it may make REVIEW-01 unnecessary.
- **One shared booking object.** Use a single `BookingDetail` DTO for BOOK-01, BOOK-02 and BOOK-04. It should include providerName, branch address, roomName, totalPaid, discount, `cancelledBy` and `payoutReceiverEmail` (the latter on the booking request).
- **Endpoints and fields to cut:**
  - MEMBER-01, because the authenticated CP service is the authoritative source of membership;
  - `searchUrl`;
  - `eligibleMembership`;
  - the unused PP payment states;
  - the separate `EventProvider` DTO, by reusing the search summary instead.
- **Complete the TW-M01 typing.** Give `subcategories` and `comments` proper types. Preset feedback needs `label` and `starGroup` fields.
- **Concrete error codes,** plus a `details[]` array for field-level validation errors.
- **Idempotency.** Put unique constraints on `requestId` and `paymentReference`. A repeat request with the same body returns the original booking; a different body returns 409.

### Shared rules to write down

- **One canonical enum list,** using codes rather than display strings, for:
  - amenities and services (the PP-ROOM-S06 list and the search list currently differ);
  - bed types;
  - provider categories;
  - country codes and city IDs.
- **Search semantics.** The "OR" rule contradicts the SRS example, so we define the combination of FTS and filters through about five worked test cases.
- **Availability rule.** Available = quantity − overlapping PENDING/CONFIRMED bookings over `[checkIn, checkOut)`, in the property's local date.
- **Timezone.** Use property-local dates for stays and review eligibility.
- **Cancellation policy.** Decide who can cancel, up to when, and whether the full amount is returned.
- **Rating statistics.** Define the formulas, rounding, and the denominator for preset-feedback percentages.
- **Event recommendations.** Define the tie-break rule, what happens when fewer than two providers qualify, and how providers with no ratings are treated.
- **Pagination.** Set the cursor format and the maximum `limit`.

### Architecture and integration

- **Reservation shard key (BE-M07).** We propose branch country: two shards, and a search by city hits only one.
- **Partner auth (INT-M03).** We propose each backend signs a short-lived JWT with its own private key and the receiver verifies it with the partner's public key. The same token authenticates the socket handshake.
- **HTTPS.** ✅ Deploy on Render. Every public service gets free, trusted HTTPS from Render, so we run no front-door server of our own (D22, updated 29 Nov).
- **Images.** ✅ Provider logos and room photos are stored in Cloudflare R2, because the two backend instances on Render cannot share a disk. The backend still resizes them (A09, updated 29 Nov).
- **Socket for event recommendations.** Decide who hosts the server: PP as host with CP as client, or a Socket.IO ack that replaces the EVENT-01/02 pair.
- **Payout status updates.** ✅ The payout job asks PayPal for each pending payout's status until it succeeds or fails (D05, updated 4 Dec: webhook dropped, as each provider's own PayPal app would need one).
- **Delivery and retry for BOOK-04 notifications.** We propose an outbox table on PP with retries, and CP de-duplicating on `eventId`.

### Process and scope

- **Contract deadline.** It was due Fri 20 Nov 18:00. Confirm v0.2 was committed on time, and publish these changes as v0.3 with a changelog.
- **Contract record.** Name the CP and PP team leads and record the frontend level (Medium) in the contract.
- **PMS scope.** Ask the lecturer whether PP-PMS-S01's evidence ("matches the two-squad contract") requires a partner squad at Medium.
