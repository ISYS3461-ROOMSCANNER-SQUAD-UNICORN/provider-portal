# Module report: Payout Job

Ticket #161 · branch `161-payout-job` · 31 Dec 2026

## What it does

When a customer must get their money back, PP first writes the refund on a "to pay" list. The Payout Job is the cashier: every 30 seconds it takes refunds from the list, asks PayPal to pay each one from the hotel's account, and keeps asking PayPal "did it arrive?" until the answer is yes or no. Then it tells the Customer Portal (CP).

## Why it exists

Cancelling a paid booking (#160) or refusing a booking after payment (#184) only saves the refund. Nothing sent the money. PayPal can also be slow or down, so the money is sent by a job that can try again, not while the receptionist waits.

## How it works

1. Every 30 seconds one backend copy takes the lock and runs the job. The other copy skips.
2. In the US and then the Canada booking database, it takes up to 10 `PENDING` refunds, least recently tried first.
3. **Not sent yet:** it sends the refund through PayPal Payouts with the hotel's own keys. Our payout ID goes with it. PayPal's batch ID and the sent time are saved. The status stays `PENDING` and CP hears nothing yet.
4. **Already sent:** it asks PayPal for the result.
5. **Paid or failed:** the result, the new version and the notice to CP are saved together: all or nothing. The Booking Notice Sender (#144) delivers the notice.
6. **PayPal clearly refuses** (for example not enough money): the refund becomes `FAILED` with PayPal's reason, and CP is told.
7. **No clear answer** (PayPal is down, a timeout, wrong or missing keys): nothing changes, and the next run tries again.

## Diagrams

Components (source: [c4-component.drawio](./c4-component.drawio)):

![Payout job components](./c4-component.drawio.png)

Sending one refund and saving its result (source: [code-sequence.drawio](./code-sequence.drawio)):

![Payout job sequence](./code-sequence.drawio.png)

## Key files

- [PayoutJob.java](../../../backend/src/main/java/com/roomscanner/provider/booking/internal/service/PayoutJob.java#L29): the job.
  - `run` (:53): the lock, both databases, one try/catch per refund.
  - `stopSendingOld` (:76): the 25-day stop.
  - `takePending` (:85): takes the next refunds.
  - `send` (:101) / `check` (:117): one PayPal call each.
  - `finish` (:123): saves the result, version and notice together.
- [PayoutSender.java](../../../backend/src/main/java/com/roomscanner/provider/payment/PayoutSender.java): what Booking may ask Payment to do.
- [PayPalPayoutSender.java](../../../backend/src/main/java/com/roomscanner/provider/payment/internal/PayPalPayoutSender.java): the PayPal calls and what each answer means.
- [PayPalClient.java](../../../backend/src/main/java/com/roomscanner/provider/payment/internal/PayPalClient.java): reads the hotel's keys and logs in to PayPal. The payment check (#159) uses it too.
- [BookingChanges.java](../../../backend/src/main/java/com/roomscanner/provider/booking/internal/service/BookingChanges.java): `refundFinished` saves the notice for a refund with a booking.
- [BookingStore.java](../../../backend/src/main/java/com/roomscanner/provider/booking/internal/repository/BookingStore.java): `saveReturnPayoutNotice` does the same for a refund without a booking.
- [SchedulerLockConfiguration.java](../../../backend/src/main/java/com/roomscanner/provider/platform/internal/SchedulerLockConfiguration.java): the lock, kept in the main database's `shedlock` table.

## Gotchas and decisions

- **Nobody is paid twice.** PayPal pays a payout ID only once. Checked in the sandbox on 31 Dec: a repeat is refused with a link to the first payout, and the job takes the batch ID from that link. PayPal checks this before the balance and the receiver, so any other refusal means the money was never sent.
- **Never sent after 25 days.** PayPal remembers an ID for 30 days. After that a repeat could pay twice, so the job stops and logs an error.
- **Some refunds need a person.** No screen shows them yet. S5 runs this on both booking databases and looks each one up in PayPal:

  ```sql
  SELECT id, payment_reference, paypal_batch_id, sent_at, created_at
  FROM booking.return_payout
  WHERE status = 'PENDING' AND created_at < now() - INTERVAL '1 day';
  ```

  An empty `paypal_batch_id` with a `sent_at` means the job has given up on it. The rest are still being tried: PayPal may be holding the money until the customer accepts it, or the hotel's keys may be wrong.
- **Changing the hotel's PayPal account** is not built yet (C5.1). When it is, it must accept only keys of the same PayPal account. Otherwise a refund could be paid from both accounts.
- **PayPal's fee.** The hotel pays it on top: $0.25 for a $1 refund in the sandbox.
- **A failed refund is not tried again by itself.** A "Retry payout" button is a later card.
- **The lock lasts at most 10 minutes.** The slowest run is 2 countries × 10 refunds × 26 s = 520 s. If you raise the batch size or the time limits, keep this true.
- **Two threads for jobs** (`spring.task.scheduling.pool.size`), so slow refunds never hold up notices to CP.
- **No new settings on the server.** It needs `PAYPAL_KEYS_SECRET`, which is already there.

## How to test it

Docker must be running. Then:

```bash
cd backend && ./mvnw test
```

Green means `BUILD SUCCESS`. No test calls the real PayPal.

- `PayoutJobTests` (11): send then succeed in both countries, a refusal, a retry with the same ID, a refund without a booking, the check list, the 25-day stop, stuck refunds, the lock, and saving a result only once and only with its notice.
- `PayPalPayoutSenderTests` (21): PayPal's real answers, copied from the sandbox.
