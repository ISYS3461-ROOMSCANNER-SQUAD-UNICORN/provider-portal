# S4 Booking: actions and flows

| # | Receptionist action | Requirement | Page (mock file) | URL path |
|---|---|---|---|---|
| A1 | View bookings by status (Waiting, Approved, Cancelled, Past) | PP-ROOM-M02, PP-BOOK-S01 | `bookings.html` | `/bookings?status=waiting\|approved\|cancelled\|past` |
| A2 | See a new booking arrive | PP-ROOM-M02 (newest pending first); live toast is stretch S09 | `bookings.html` | `/bookings?status=waiting` |
| A3 | Open booking details | PP-BOOK-S01, PP-BOOK-S02, PP-MONEY-M01 | `booking-detail.html` | `/bookings/:bookingId` |
| A4 | Approve a waiting booking | PP-MONEY-S01, PP-MONEY-M01 | `booking-detail.html` | `/bookings/:bookingId` |
| A5 | Archive a finished booking | PP-ROOM-M02 | `booking-detail.html?state=cancelled` or `?state=past` | `/bookings/:bookingId` |

Decline and cancel start on the booking details page but belong to S5: see `../S5-Payments/functional_actions_flows.md`.

## A1. View bookings by status
**Start:** Bookings page (sidebar "Bookings", which shows the waiting count).
1. The page opens on the **Waiting** tab. Bookings are listed newest first, each with guest, room and branch, dates and nights, guests, total and status.
2. Click **Approved**, **Cancelled** or **Past** → the list changes to that status (`bookings.html?state=approved`, `?state=cancelled`, `?state=past`). Past bookings show a **Completed** tag. Each tab shows its count.
3. Bookings from both branches (New York Midtown and Toronto Harbourfront) are in one list.

**End:** The receptionist sees every booking with the chosen status.
**If it goes wrong:** No bookings with that status → "No bookings waiting" message (`bookings.html?state=empty`). The list can't load → "Couldn't load bookings." with **Try again** (`bookings.html?state=error`). While loading → grey placeholder rows (`bookings.html?state=loading`).

## A2. See a new booking arrive
**Start:** Bookings page, Waiting tab.
1. A guest pays in the Customer Portal and the booking is saved as Waiting.
2. The receptionist opens or reloads the Waiting tab → the new booking is at the top, marked **Just now**.
3. Mock only: a toast "New booking from Emma Tran · Deluxe King, 15–17 Dec" pops up with **View**. Click **View** → booking details.

**End:** The new booking is at the top of the Waiting list.
**If it goes wrong:** Same as A1.
**Note:** Live push (stretch goal S09) was dropped on 4 Dec. In the real app the list loads fresh each time it's opened. The toast shows the idea if S09 comes back.

## A3. Open booking details
**Start:** Bookings page, any tab.
1. Click a booking row or the guest's name → the booking details page opens (crumbs: Bookings › US-1044).
2. The page shows: status tag; stay (room, branch and address, check-in, check-out, nights, adults and children, rooms, with "up to 2 allowed" because rooms can't exceed adults + children); guest and contact (name, email, phone, membership, PayPal email for refunds); price ($120.00 × 2 nights = $240.00, Premium discount 10% −$24.00, total paid $216.00 USD); payment (PayPal, Captured, paid to your PayPal account, payment reference).
3. A waiting booking shows "Waiting for your decision". It holds the room and never expires on its own.

**End:** The receptionist has everything needed to approve or decline.
**If it goes wrong:** The booking can't load → "Couldn't load this booking." with **Try again** and **Back to bookings** (`booking-detail.html?state=error`). While loading → placeholders (`booking-detail.html?state=loading`).

## A4. Approve a waiting booking
**Start:** Booking details of a waiting booking (`booking-detail.html?state=waiting`).
1. Read the details.
2. Click **Approve booking** (the pink button) → the tag changes to **Approved** and a green line says "Approved on 14 Dec 2026, 09:40. Emma was told her booking is confirmed. She wasn't charged again."
3. **Approve booking** and **Decline** are replaced by **Cancel booking**.

**End:** Booking details, Approved state (`booking-detail.html?state=approved`). The booking moves from the Waiting tab to the Approved tab, and the Customer Portal is told.
**If it goes wrong:** The page can't reach the server → error state (`booking-detail.html?state=error`); the booking stays Waiting. Not mocked: the guest cancelled in the Customer Portal while the page was open. The app should reload the booking and show it as Cancelled.

## A5. Archive a finished booking
**Start:** Booking details of a cancelled booking (`booking-detail.html?state=cancelled`) or a past one (`booking-detail.html?state=past`, tag **Completed**, opened from the Past tab). Waiting and approved bookings can't be archived.
1. Click **Archive** → a dialog says the booking leaves the lists but all its records are kept (booking, payment and, for a cancelled booking, refund).
2. Click **Archive booking** → back to the Bookings page; the booking is no longer listed. Or click **Keep in lists** to close the dialog.

**End:** Bookings page without US-1044. Nothing was cancelled, deleted or refunded by archiving.
**If it goes wrong:** Not mocked; the app keeps the booking in the list and shows an error under the dialog.
