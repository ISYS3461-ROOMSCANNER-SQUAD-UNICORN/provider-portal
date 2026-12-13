# Mock UI

Clickable mock-ups of every Provider Portal screen (ticket #131).

**How to view:** open `index.html` in a browser, or run `python3 -m http.server 5180 --directory frontend/src/shared/mocks` from the repo root and go to http://localhost:5180. Click through flows with the menu and buttons. The dashed **Show state** bar on each page switches between its loading, empty, error and other versions.

**Design rules:** [docs/design/design-guidelines.md](../../../../docs/design/design-guidelines.md). Colors and sizes live in `_design/tokens.css`, components in `_design/mock.css`. Don't add colors to a page; use the tokens.

**Folders:** one per slice. Each has its screens plus `functional_actions_flows.md`, which lists every receptionist action with its requirement ID, page, URL path and click-by-click steps.

The Receptionist is the only user. Search and Event have no screens in PP because CP shows them.

## Screens

### Auth (S1) · `S1-Accounts/`
- [x] Register · `register.html`
- [x] Activate account · `activate.html`
- [x] Log in · `login.html`
- [x] Sign in with Google and complete details · `google-details.html`

### Profile (S1) · `S1-Accounts/`
- [x] View and edit profile · `profile.html`
- [x] Upload logo · `profile.html`
- [x] PayPal account · `profile.html`

### Property (S2) · `S2-Property/`
- [x] Branch list · `branches.html`
- [x] Branch form (create and edit) · `branch-form.html`
- [x] Room list per branch · `rooms.html`
- [x] Room form with images and amenities · `room-form.html`
- [x] Choose a discount for a room · `room-form.html`

### Discounts (S2) · `S2-Property/`
- [x] Discount package list · `discounts.html`
- [x] Discount package form · `discount-form.html`

### Bookings (S4, S5) · `S4-Booking/`, `S5-Payments/`
- [x] Booking lists by status · `S4-Booking/bookings.html`
- [x] Booking details · `S4-Booking/booking-detail.html`
- [x] Approve or cancel a booking · `S4-Booking/booking-detail.html`, `S5-Payments/cancel-booking.html`
- [x] Refund result · `S5-Payments/refund-status.html`
- [x] New bookings appearing live · `S4-Booking/bookings.html` (stretch S09 was dropped on 4 Dec, so this is a nice-to-have)

### Ratings (S3) · `S3-Ratings/`
- [x] Rating statistics · `ratings.html` (Lam's mock, restyled)
- [x] Comments · `ratings.html`
- [x] "No rating yet" · `ratings.html`

### Subscription (S1) · `S1-Accounts/`
- [x] PMS status and active period · `subscription.html` (Lam's mock, restyled)
- [x] Pay $200 with PayPal · `subscription.html`
- [x] Return page for payment success or cancel · `payment-return.html`

### Shared (all) · `Shared/`
- [x] Layout and navigation · `layout.html`
- [x] 404 page · `not-found.html`
- [x] Loading and error states · `states.html`
