# S4 Booking: Component Diagram Reading Notes

Moved from the Booking component diagram to keep it readable (PR #96). Component responsibilities and behaviour are unchanged.

## Booking safety and save before sending (D11 / D19 / D20)

Quote / reservation writes check inventory under a per-room transaction lock.
One shard transaction saves the booking / payout change and outgoing_message.
Send after commit; retries reuse the saved eventId and payload.
Verified capture first; identical retries reuse the original booking or payout.

## Partner routes — /partner/v1

BOOK-00: POST /bookings/quote
BOOK-01: POST /bookings
BOOK-02: GET /bookings/{bookingId}
BOOK-05: GET /customers/{customerId}/bookings
BOOK-03: POST /bookings/{bookingId}/cancellation-requests (S5)
BOOK-04: POST /booking-outcomes (PP sends to CP)

## Routing: branch country for a new quote; US- / CA- prefix for existing IDs.

Cross-country lists and jobs read both stores; merge results in the data layer.

## 1 · Interfaces and scope

Blue = PP-owned; grey = partner / external system. Light blue = Booking internals.
Solid arrows = calls / data operations; dashed arrows = DTO / model use.
Interface → service denotes the implementation behind the declared Java call.
Only Booking is expanded. Website endpoint suffixes remain unspecified.

## 2 · Holds and two backend copies

A hold counts only while unused and unexpired (15 minutes). Pending bookings never expire.
Paid after expiry: recheck inventory; free → locked price; unavailable → payout, no booking.
Weekly cleanup removes unused expired quotes older than 30 days; it does not release holds.
Two stateless backend copies share persistent stores and Main-database ShedLock (payout jobs only; notices are held row by row).
Payout safety job queries status; it does not automatically create another payout.

## 3 · Merged API contract

Endpoint and payload names follow the merged [API contract](https://github.com/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/api-contract/blob/main/README.md),
including the S4 changes in PR #2 and the S5 notification changes in PR #6.
S5 owns BOOK-03. BOOK-04 carries eventId, eventType, booking, returnPayout and occurredAt;
all fields are present, and nullable fields are explicitly null.
Normally booking contains BookingDetail and returnPayout is null. For PAYOUT_UPDATED
when booking creation failed after payment, booking is null and returnPayout contains
the payout reference, quoteId, original paymentReference, amount, status and failureCause.
Both outcomes use the saved outgoing_message and the same notice sender after commit;
retries reuse the saved eventId and payload.
Internal Java calls and SQL/JDBC are labelled as used; REST labels apply to actual network APIs.

## Sources: entities-rationale §§2–5, 7; entities-architecture A03/A05/A06/A08/A15; decisions D03/D04/D05/D19/D20/D27; CommonRequirements §2.1, BE-M01–M08.


## Consolidated diagram arrows

The diagram groups repeated call paths around the three existing Booking services. These are in-process Java calls, not a new runtime component.

- Internal interface dispatch: Quote and Hold Service handles quote/hold; Booking Service handles create/approve/list; Cancellation and Payout Service handles cancel/start payout.
- Repository access: Quote and Hold Service reads availability and writes quotes; Booking Service reads/writes bookings and notices; Cancellation and Payout Service saves cancellation/payout changes and notices.
- Property calls: Quote and Hold Service gets room/branch country; Booking Service gets name snapshots, city and time zone.
- Payment calls: Quote and Hold Service gets the payee merchant ID; Booking Service verifies the capture, payee, amount and currency; Cancellation and Payout Service sends a separate payout and queries its status.

Booking Jobs retains the payout safety check for attempts pending over 10 minutes. It queries status and never creates a new payout attempt automatically.
