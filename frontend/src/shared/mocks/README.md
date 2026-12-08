# Mock Data

Fake data for building the Provider Portal screens before the backend is ready.

## The rule

**Only `services` read from this folder.** UI files and hooks never import mocks directly.

```
ui  →  hooks  →  services  →  mocks   (now)
ui  →  hooks  →  services  →  /api/v1 (later)
```

When the backend endpoint is ready, the owner changes only the service function. The hook and the UI stay as they are (FE-L01–L05).

```js
// features/ratings/services/ratingService.js
import { ratingStats } from '../../../shared/mocks/ratings';

export async function getRatingStats(providerId) {
  // TODO: replace with GET /api/v1/providers/{providerId}/ratings
  return ratingStats;
}
```

## How to write mock data

- **Use the API contract's field names and shapes.** A mock that matches the contract means no UI changes when we switch to the real API.
- **One file per feature**, named after the feature folder: `auth.js`, `profile.js`, `property.js`, `discounts.js`, `bookings.js`, `ratings.js`, `subscription.js`.
- **Include the awkward cases**, not just the happy path: an empty list, a long name, a missing image, a `null` rating, and a booking in every status.
- **Make it look real.** Use branches in the USA and Canada and prices in US dollars.
- **No real personal data.** Use made-up names, emails and phone numbers.

## Screens to mock

The Receptionist is the only user. Search and Event have no screens in PP because CP shows them.

| Feature | Slice | Screens |
|---|---|---|
| `auth` | S1 | Register, activate account, log in, Google sign-in and complete details |
| `profile` | S1 | View and edit profile, upload logo, PayPal account |
| `property` | S2 | Branch list and form, room list per branch, room form with images and amenities, choose a discount for a room |
| `discounts` | S2 | Discount package list and form |
| `bookings` | S4, S5 | Booking lists by status, booking details, approve or cancel, refund result, new bookings appearing live |
| `ratings` | S3 | Rating statistics (overall, service, friendliness, room; option percentages by star group) and comments; "No rating yet" |
| `subscription` | S1 | PMS status and active period, pay $200 with PayPal, return page for success or cancel |
| `shared` | All | Layout and navigation, 404 page, loading and error states |
