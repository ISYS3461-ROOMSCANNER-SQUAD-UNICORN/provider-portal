# S5 Payments & Cancellation: actions and flows

| # | Receptionist action | Requirement | Page (mock file) | URL path |
|---|---|---|---|---|
| A1 | Decline a waiting booking (and refund the guest) | PP-MONEY-S01, PP-MONEY-M02, PP-BOOK-S02 | `cancel-booking.html?state=decline` | `/bookings/:bookingId` |
| A2 | Cancel an approved booking (and refund the guest) | PP-MONEY-S01, PP-MONEY-M02 | `cancel-booking.html?state=cancel` | `/bookings/:bookingId` |
| A3 | Try to cancel an approved booking on or after the check-in date | PP-MONEY-S01 (rule D06, error D26) | `cancel-booking.html?state=late` | `/bookings/:bookingId` |
| A4 | See refund status | PP-MONEY-M03 | `refund-status.html` | `/bookings/:bookingId` |
| A5 | Try a failed refund again | PP-MONEY-M02, PP-MONEY-M03 | `refund-status.html?state=failed` | `/bookings/:bookingId` |

The cancel dialog and refund section are part of the booking details page in the real app, so every action stays on `/bookings/:bookingId`.

Money rules for all actions:
- The guest always gets the full amount paid back ($216.00 in the example).
- The money goes from the provider's PayPal account to the guest's PayPal email as a **new payout**. It is not a refund of the original payment.
- Cancelling the booking, creating refund attempt 1 and telling the Customer Portal happen together, or not at all.
- The original payment reference and the payout reference both stay visible after cancelling.

## A1. Decline a waiting booking
**Start:** Booking details of a waiting booking (`../S4-Booking/booking-detail.html?state=waiting`).
1. Click **Decline** → a dialog opens: "Decline Emma Tran's booking?" It says the room is freed for 15–17 Dec and that Emma gets the full $216.00 back to emma.tran@example.com as a new payout from your PayPal account.
2. Optional: type a reason for the guest.
3. Click **Decline and refund $216.00** (red button). Or click **Keep booking** to close without changes.

**End:** The refund section of the cancelled booking (`refund-status.html?state=pending`): booking tag **Cancelled**, refund tag **Pending**, "Refund on its way". The room is free again and the Customer Portal is told.
**Note:** A waiting booking can be declined at any time, even on or after the check-in date, so a booking you never approved never keeps the guest's money. The check-in limit in A3 is only for approved bookings.
**If it goes wrong:** Server can't be reached → nothing is saved and no money moves; the dialog stays open with an error (not mocked separately).

## A2. Cancel an approved booking
**Start:** Booking details of an approved booking (`../S4-Booking/booking-detail.html?state=approved`).
1. Click **Cancel booking** → a dialog opens: "Cancel Emma Tran's booking?" with the same refund explanation as A1.
2. Optional: type a reason for the guest.
3. Click **Cancel and refund $216.00** (red button). Or click **Keep booking**.

**End:** Refund section, Pending (`refund-status.html?state=pending`). The booking moves to the Cancelled tab.
**If it goes wrong:** Check-in date reached → see A3. Server can't be reached → same as A1.

## A3. Try to cancel an approved booking on or after the check-in date
**Start:** Booking details of an approved booking whose check-in is today (`cancel-booking.html?state=late`).
1. There is no **Cancel booking** button. In its place: "Check-in is today. Approved bookings can only be cancelled before check-in."
2. The receptionist can still see the booking and its payment, but can't cancel it or refund it from here.

**End:** Booking details, still **Approved**. No refund was created.
**If it goes wrong:** The page was opened before check-in day and **Cancel booking** is clicked and confirmed after midnight (branch time) → the server refuses (`422 BOOKING_NOT_CANCELLABLE`) and a dialog says "Approved bookings can only be cancelled before the check-in date." and "Nothing changed and no money moved." Click **Back to booking** (`cancel-booking.html?state=race`). The check uses the property's local date, so a booking for 15 Dec can be cancelled until the end of 14 Dec in New York.

## A4. See refund status
**Start:** Booking details of a cancelled booking (`../S4-Booking/booking-detail.html?state=cancelled`), which shows a short "Refund to guest" card.
1. Click **See refund status** → the refund section opens (crumbs: Bookings › US-1044 › Refund).
2. It shows the booking tag **Cancelled** next to the refund tag, so the two are never confused:
   - **Pending** (`?state=pending`): "Refund on its way." PayPal batch ID says "Waiting for PayPal".
   - **Sent** (`?state=sent`): "Refund sent." with the PayPal batch ID and date.
   - **Failed** (`?state=failed`): "Refund failed." with PayPal's reason, for example "Receiver account is restricted".
3. Every state shows the amount, from and to, the payout reference (US-return-777), the PayPal batch ID and the original payment reference (8MC585209K746392H). The **Attempts** table lists every try.

**End:** The receptionist knows whether the guest has the money and can answer the guest with the references.
**If it goes wrong:** Can't load → "Couldn't load the refund status. The refund itself isn't affected." with **Try again** (`?state=error`). While loading → placeholders (`?state=loading`).

## A5. Try a failed refund again
**Start:** Refund section, Failed (`refund-status.html?state=failed`).
1. Ask the guest to fix their PayPal account (the reason on screen says what PayPal reported).
2. Click **Try again** (pink button) → a dialog: "Send the refund again?" It says $216.00 goes to emma.tran@example.com as attempt 2, and that attempt 1 failed, so the guest hasn't been paid yet.
3. Click **Send $216.00 again**. Or click **Not now**.

**End:** Refund section, Attempt 2 (`refund-status.html?state=retry`): refund tag **Pending**, new payout reference US-return-778, and the Attempts table shows attempt 2 (Pending) above attempt 1 (Failed, with its reason).
**If it goes wrong:** Attempt 2 can fail too; the page goes back to Failed and **Try again** creates attempt 3. There is no automatic retry, and **Try again** only shows while the latest attempt has failed, so money is never sent twice by mistake.
