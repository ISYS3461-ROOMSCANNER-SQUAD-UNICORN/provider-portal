# S5 Payments & Cancellation: Feature Walk-Through

This trace follows one paid booking from the cancel click to the last saved row: the booking is cancelled, the money is returned through PayPal, PayPal reports the result, and the Customer Portal (CP) is told (M1-P02). Box names come from the [Payment component diagram](../diagrams/backend-component-payment.drawio.png) and the [system context diagram](../diagrams/system-context.drawio.png). Booking's inner parts come from the [Booking component diagram](../diagrams/backend-component-booking.drawio.png) (#96). Tables are explained in [s5-data.md](s5-data.md).

**Example:** booking `US-…-900` in New York, check-in 10 Dec 2026, paid $216.00. Today is 5 Dec.

## A. The customer cancels through CP

1. The customer clicks **Cancel** in CP. **CP → PP, BOOK-03** [REST, HTTPS, JSON, signed pass]: `POST /partner/v1/bookings/US-…-900/cancellation-requests` with `customerId`, `requestId` and an optional reason.
2. **Render** passes the request to one of the two backend instances. **Booking Partner Controller** checks CP's pass (A06) and that the customer owns the booking, then calls the **Cancellation and Payout Service**.
3. The **Booking Shard Router** reads the `US-` prefix of the booking ID and opens **Booking database: USA** (D27). The **Booking Repository** loads the `booking` row.
4. **Rule check (D06):** a customer may cancel only before the check-in date, in the property's local calendar. Booking asks **Property** for the property's time zone. 5 Dec is before 10 Dec, so it continues.
5. **One transaction** in Booking database: USA saves three things together, or nothing:
   - `booking`: `status` = `CANCELLED`, `cancelled_by` = `CUSTOMER`, `cancel_reason`, `decided_at`. The rooms are free again at once, because cancelled bookings no longer count.
   - `return_payout`: attempt 1, `PENDING`, the full $216.00 (D06), with the quote, booking, original `payment_reference` and `payout_email` copied in.
   - `outgoing_message`: type `BOOKING_CANCELLED`.
6. PP replies **200** with the booking (`BookingDetail`), showing `cancelledBy: CUSTOMER` and `returnPayoutStatus: PENDING`. CP shows "Cancelled, refund pending".

## B. The receptionist cancels instead

7. The receptionist clicks **Cancel** (or **Decline** on a pending booking) in `features/bookings`: **UI → hook → service → `/api/v1`** with the access token. **Booking Website Controller** calls the same cancellation service.
8. Only two things differ: the rule allows any time **before check-in**, and `cancelled_by` = `RECEPTIONIST`. Declining a pending booking is the same cancellation (D06). From here the trace continues at step 5.

## C. The money goes back

9. After the transaction is saved, Booking calls the **Payment Service Interface** ("send a payout"). **Payment Service → PayPal Gateway → PayPal Sandbox**, Payouts [REST, HTTPS, JSON]: $216.00 to the customer's `payout_email`, with the payout's own ID (`US-return-777`) as our reference. This is a **new payment** from the provider's side, not a refund of the original (PP-MONEY-M02). PayPal's `paypal_batch_id` is saved on the `return_payout` row.
10. The **Booking Notice Sender**, started by **Booking Jobs**, sends the saved notice: **PP → CP, BOOK-04** [REST, HTTPS, JSON, signed pass], `POST /partner/v1/booking-outcomes`, type `BOOKING_CANCELLED`. CP answers **200**, and `outgoing_message.sent_at` is set. Both backend instances run the job, but the one that takes a notice holds it for 5 minutes, so the other skips it.

## D. PayPal reports the result

11. **PayPal Sandbox → PP** [REST, HTTPS, JSON]: `POST /api/v1/webhooks/paypal`. **PayPal Notice Controller → Payment Service**, which checks that the message really comes from PayPal (D05).
12. **Payment Service → Booking Public Interface** ("verified payout result"). The `US-` prefix on `US-return-777` names **Booking database: USA**, so no search across databases is needed.
13. **One transaction:** `return_payout.status` becomes `SUCCEEDED` (or `FAILED` with PayPal's `failure_cause`), only if it is still `PENDING`, together with a new `outgoing_message` of type `PAYOUT_UPDATED`. A repeated PayPal message changes nothing.
14. The **Booking Notice Sender** sends **BOOK-04** `PAYOUT_UPDATED` to CP. CP shows "Refund sent". **Last saved row:** `outgoing_message.sent_at` for this notice.

**Safety net (D05):** if PayPal stays silent, **Booking Jobs** finds any payout still `PENDING` after 10 minutes and asks the **Payment Service Interface** to check it with PayPal through the **PayPal Gateway**, then continues from step 12.

## E. When CP is down (D20)

15. At step 10 or 14 CP does not answer. The notice stays in `outgoing_message`; the Booking Notice Sender adds 1 to `attempts`, stores `last_error`, and sets `next_attempt_at` to try again after 10 s, 30 s, 1 min, 2 min, 5 min, then every 10 min, with no limit. Only a 200 reply counts as received. The same notice `id` is sent each time, so CP ignores repeats. After 10 failures the notice is flagged for the team and PP keeps trying; meanwhile CP can still read the booking with BOOK-02 or BOOK-05.

## F. What can go wrong

- **Too late to cancel.** The customer tries on 10 Dec, the check-in day. At step 4 the rule fails and PP replies **`422 BOOKING_NOT_CANCELLABLE`** (D26). Nothing is saved and no money moves. CP shows "This booking can no longer be cancelled".
- **The payout fails.** PayPal rejects the payout email. At step 13 the payout becomes `FAILED` with PayPal's reason, and CP shows "Refund failed" with that reason. The receptionist can press **Try again**, which creates attempt 2 (proposal, rationale §10).
