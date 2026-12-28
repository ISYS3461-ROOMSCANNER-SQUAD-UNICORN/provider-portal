# S5 Payments & Cancellation: Data Model

## Overview

Slice S5 covers how a provider receives payment, how the customer's money is returned after a cancellation, and how the Customer Portal (CP) is told about each outcome (M1-D01, M1-P01). It relies on three tables, named as in the [ER diagram](../diagrams/entities-erd.drawio.png):

| Table | Owned by | Stored in |
|---|---|---|
| `return_payout` | Booking module | Booking databases (USA and Canada) |
| `outgoing_message` | Booking module | Booking databases |
| `provider_payment_account` | Payment module | Main database |

## 1. `return_payout`: returning the customer's money

**Purpose.** When a paid booking is cancelled, the provider must return the money as a *separate* payment to the customer, and PP must report whether it is pending, has failed or has succeeded, with the reason for any failure (PP-MONEY-M02, PP-MONEY-M03, SRS §2.6.2). Each row records one attempt.

**Links.** Every row belongs to a price quote (`quote_id`, required) and, when one exists, to a booking (`booking_id`, optional). A booking may not exist: the customer may have paid just as the last room was taken (D04). For this case the row keeps its own copy of `payment_reference` and `payout_email`.

**Design choice.** One row per attempt, numbered by `attempt_no`, so a second attempt never erases the record of the first failure (E08). We rejected storing the payout as columns on `booking`, since a retry would overwrite the first result and a failed booking would have nowhere to store its payout.

## 2. `outgoing_message`: notices to the Customer Portal

**Purpose.** PP must tell CP when a booking is confirmed or cancelled, and what happened to a returned payment (PP-MONEY-S01, SRS §2.6.1; PP-MONEY-M03). Each row is one notice, and `type` names the event: `BOOKING_CONFIRMED`, `BOOKING_CANCELLED` or `PAYOUT_UPDATED`. Like a payout, it belongs to a quote and, where one exists, to a booking.

**Design choice.** PP saves the notice first and sends it afterwards, retrying with growing gaps until CP accepts it (D20). Each notice carries its `id`, so CP can ignore one it has already received. We rejected sending notices directly, because a notice would be lost whenever CP was unavailable.

**Why it sits in the booking databases.** A notice is saved together with the change it reports: either both are saved or neither is. A booking therefore cannot be confirmed without its notice also being saved. Delivery is then retried until CP accepts it; after 10 failures the notice is flagged for the team and PP keeps trying. The cost is that the retry process must check both booking databases.

## 3. `provider_payment_account`: where the provider is paid

**Purpose.** Customers pay providers directly through PayPal (PP-MONEY-M01, SRS §2.6.2), so PP tells CP which account to pay in the price quote (D03). The key, `provider_id`, links to `provider_account`, so each provider has at most one account. `paypal_merchant_id` is PayPal's permanent identifier for that account.

**Design choice.** The receptionist adds the account through **Connect with PayPal**: they sign in to PayPal, and PayPal confirms which account it is. We rejected typing a PayPal email address, because one typing error could silently send customers' money to a stranger.

## 4. Why Booking owns `return_payout`

A cancellation changes three records at once: the booking becomes `CANCELLED`, payout attempt 1 is created as `PENDING`, and a `BOOKING_CANCELLED` notice is created. These must succeed or fail together, which is only guaranteed within one database, and only the Booking module knows which booking database holds a given booking. The Payment module is the link to PayPal: it sends the money and passes PayPal's reply to Booking (rationale §3).

## 5. Payout status

| Status | When it is set |
|---|---|
| `PENDING` | The attempt is created with the cancellation (or failed booking). PP then sends the payment to PayPal. |
| `SUCCEEDED` | PayPal confirms the payment went through (D05). |
| `FAILED` | PayPal reports a failure; its reason is stored in `failure_cause`. |

PP checks that each message genuinely comes from PayPal, and changes a status only while it is `PENDING`, so a repeated message has no effect. If PayPal has not replied after 10 minutes, PP asks it directly (D05). Every change also creates a `PAYOUT_UPDATED` notice for CP (PP-MONEY-M03).

Who cancelled is recorded on the booking (slice S4) as `cancelled_by`: `CUSTOMER` or `RECEPTIONIST` (D06).

## 6. Rules enforced by the database

These hold even if the application code has an error (rationale §7):

- Every payout belongs to a price quote.
- Payout attempts for one quote are never numbered twice (`quote_id` and `attempt_no` are unique together).
- A provider has at most one payment account, and a PayPal account cannot be connected to two providers (`paypal_merchant_id` is unique).
- A notice exists if and only if the change it reports was saved.

## 7. Assumptions recorded on #76

Two questions remain open (rationale §10); this report uses the proposed answers:

- **Second payout attempt:** the receptionist starts it by pressing "Try again". There is no automatic retry, so money is never sent twice by mistake.
- **A notice that fails ten times:** it is flagged for the team and PP keeps trying. CP can still read any booking's current state from the booking list.

The changes agreed at the data model session on 27 Nov (#44) are included.

**Sources:** [PP SRS](../ProviderPortalSRS_v1.0.pdf) §2.6; [entities rationale](../entities-rationale.md) §§3, 4.14, 5.3–5.4, 7, 10; [architecture](../entities-architecture.md) E07, E08; [decisions](../decisions.md) D03–D06, D20.
