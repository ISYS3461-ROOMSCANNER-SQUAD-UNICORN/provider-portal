# Module report: Booking Notice Sender

Ticket #144 · branch `144-notices-to-cp` · 28 Dec 2026

## What it does

When a booking changes (confirmed, cancelled, payout updated), PP must tell the Customer Portal (CP). PP first writes the message on a "to send" list, the notice table. The Booking Notice Sender is the postman: every second it checks the list, sends each waiting message to CP, and keeps trying until CP says "got it" (HTTP 200).

## Why it exists

CP may be down or slow. If PP sent the message only once, a single network hiccup would leave CP showing an old booking for good: a customer might never see their cancellation or refund. Saving the message first and retrying means no message is lost.

## How it works

1. Whoever changes a booking saves the change **and** its notice row in one transaction: both are saved or neither is. (The table and the one-transaction save come from #141. The services that write notices are in later tickets: #184, #186 and #160.)
2. Every second, the sender looks at the US and the Canada booking databases in turn.
3. In each one it takes up to 10 notices that are due. It moves their next try 5 minutes ahead as a "hold", so the other backend copy skips them while they are being sent.
4. For each notice it sets `eventId` (the row ID, so CP can ignore repeats), `eventType`, `occurredAt` (when the row was saved) and an empty value for the missing part. Then it signs a new one-minute pass and posts the notice to CP at `POST /partner/v1/booking-outcomes` (BOOK-04), waiting at most 15 s.
5. **CP replies 200:** the notice is marked sent and never sent again.
6. **Anything else** (another code, no reply, network error, bad payload): it counts one failure, saves the error, and sets the next try after 10 s, 30 s, 1 min, 2 min, 5 min, then every 10 min, with no limit.
7. **Telling the team:** at the 10th failure the notice is flagged and one warning goes to the log. A 401 or 403 does this at the first failure, because our key or pass is wrong and waiting won't fix it (#217). It doesn't repeat the warning on every try, and PP keeps trying.

## Diagrams

Components (source: [c4-component.drawio](./c4-component.drawio)):

![Booking Notice Sender components](./c4-component.drawio.png)

Saving and sending one notice (source: [code-sequence.drawio](./code-sequence.drawio)):

![Booking Notice Sender sequence](./code-sequence.drawio.png)

Open the `.drawio` files in draw.io to edit; the `.drawio.png` files also hold the diagram, so draw.io can open them too.

## Key files

- [BookingNoticeSender.java:35](../../../backend/src/main/java/com/roomscanner/provider/booking/internal/service/BookingNoticeSender.java#L35): the job.
  - `waitAfter` (:58): the retry waits.
  - `sendDue` (:64): runs every second, one try/catch per database and per notice.
  - `claimDue` (:82): takes due notices with SKIP LOCKED and a 5-minute hold.
  - `deliver` (:97): posts to CP with a newly signed pass, with a 15 s limit for the whole call.
  - `body` (:133): sets the event fields.
  - `markSent` (:146) / `markFailed` (:153): record the result.
- [CpPassSigner.java](../../../backend/src/main/java/com/roomscanner/provider/platform/CpPassSigner.java): signs the pass that CP checks.
- [BookingShardRouter.java:35](../../../backend/src/main/java/com/roomscanner/provider/booking/internal/repository/BookingShardRouter.java#L35): `all()` gives both booking databases.
- [BackendApplication.java:8](../../../backend/src/main/java/com/roomscanner/provider/BackendApplication.java#L8): `@EnableScheduling` turns on scheduled jobs.
- [V2__create_booking_tables.sql:111](../../../backend/src/main/resources/db/migration/booking/V2__create_booking_tables.sql#L111): the `booking.outgoing_message` table and its index of due rows.
- [BookingNoticeSenderTests.java](../../../backend/src/test/java/com/roomscanner/provider/booking/internal/service/BookingNoticeSenderTests.java): 17 tests against a small local server that stands in for CP.
- [application-test.yaml](../../../backend/src/test/resources/application-test.yaml): tests never call any CP, whatever is in `.env`.

## Gotchas and decisions

- **Every try signs a new pass.** CP only accepts calls that carry PP's signed pass, and a pass lasts one minute, so an old one is never reused. The live server needs its own `PP_PRIVATE_KEY`, and CP needs the matching public key. If CP refuses the pass, the log says so on the first try. If our own key is missing, nothing reaches CP, so notices are flagged only after 10 failures (about 50 minutes). Once it is fixed, they go out by themselves.
- **No CP address, no sending.** If neither `CP_BASE_URL` nor the fake CP is set (the default in `.env.example`), notices are saved but not sent. One warning in the log at startup says so.
- **It has its own HTTP client.** The shared CP client (`CpClient`) is for pages: it accepts any 2xx reply and gives up after 5 s. Notices count only a 200 and must save CP's reply code. Both use the same signer.
- **The payload is the `booking` or `returnPayout` object.** Code that saves a notice may include `eventId`, `eventType` and `occurredAt`; the sender always sets them again from the row, so they match it.
- **`occurredAt` is cut to milliseconds.** Postgres keeps 6 decimals and the fake CP accepts at most 3. The sender does not change dates inside `booking`, so whoever saves the notice must cut those.
- **No ShedLock.** Both backend copies run the job; the copy that takes a notice holds it for 5 minutes. The hold must outlast one batch: 10 notices × 15 s = 150 s. If you raise the batch size or the time limit, keep this true. Recorded under D20 in `docs/decisions.md`.
- **CP can see a notice twice.** If a copy stops right after CP accepts, the notice is sent again. CP ignores the repeat by its `eventId`.
- **Checks every second instead of sending inside the save.** CP still hears within about a second. If that is too slow, send right after the commit as well.
- **A restart mid-send is not counted as a failure.** The notice comes back when its hold ends.
- **"Flag for the team" is a log warning plus the `flagged` column.** Nothing shows it on a screen yet. A notice that warned after 10 other failures still warns when CP starts refusing it. If refusals stop and start again, it warns again.
- **The poll interval** is `app.notices.poll-ms` (default 1000). Tests set it to one hour and call `sendDue()` themselves.

## How to test it

Docker must be running. Then:

```bash
cd backend && ./mvnw test
```

Green means `BUILD SUCCESS` with no failures. The 17 `BookingNoticeSenderTests` cover:

- the wait table;
- a 200 reply, sent once with the right fields (US and Canada);
- a non-200 reply, or a refused connection, counted as a failure and retried later;
- a retry with a new pass and the same `eventId`;
- a pass CP refuses, and a missing signing key;
- a 401 or 403 flagged with one warning on the first try, no second warning, and delivery once CP accepts;
- a refusal after the 10th failure warning, and a 10th failure after a refusal, which both still warn;
- a notice refused before #217 was added, which still warns once;
- the flag and warning on the 10th failure of any other kind and not before, with sending carrying on;
- at most 10 notices taken in one round;
- a notice locked by the other copy being skipped;
- a notice that is mid-send not being taken by the other copy.

To watch retries by hand (tried on 28 Dec):

1. Start the app with the fake CP: `CP_MOCK_ENABLED=true ./scripts/dev.sh`
2. Open the US database: `docker compose exec db-booking-us psql -U roomscanner -d booking_us`
3. Add a test quote and one notice:

```sql
INSERT INTO booking.price_quote (id, customer_id, membership_tier, provider_id, branch_id, room_id,
  check_in, check_out, room_quantity, adults, children, nightly_price, subtotal, discount_amount, total,
  currency, expires_at)
VALUES ('US-00000000-0000-4000-8000-000000000001', 'test', 'STANDARD', gen_random_uuid(), gen_random_uuid(),
  gen_random_uuid(), '2027-01-10', '2027-01-12', 1, 2, 0, 10000, 20000, 0, 20000, 'USD', now() + interval '15 minutes');
INSERT INTO booking.outgoing_message (id, type, quote_id, payload)
VALUES (gen_random_uuid(), 'BOOKING_CONFIRMED', 'US-00000000-0000-4000-8000-000000000001', '{"booking":{"version":1}}');
```

4. Look now, then again after about 15 and 45 seconds:

```sql
SELECT attempts, last_error, next_attempt_at - now() AS next_try_in, sent_at, flagged FROM booking.outgoing_message;
```

`attempts` goes 1, 2, 3 and the wait grows from 10 s to 30 s to 1 min. `last_error` is `CP replied 400`: the pass is accepted, but this short test notice misses fields CP needs.

5. Clean up, then run `./scripts/dev.sh` to turn the fake CP off again:

```sql
DELETE FROM booking.outgoing_message WHERE quote_id = 'US-00000000-0000-4000-8000-000000000001';
DELETE FROM booking.price_quote WHERE id = 'US-00000000-0000-4000-8000-000000000001';
```
