# Quality: Resilience

Resilience is how well the Provider Portal (PP) keeps working, and keeps its records correct, when one of its parts or a partner system fails (M1-P03). This section gives two advantages and two limitations, each tied to a named part of the design.

## Advantages

**1. A message to the Customer Portal is never lost. Data model: `outgoing_message` in the booking databases (D20, R3).**
*When* a receptionist approves a booking while the Customer Portal (CP) is restarting, *our system* still confirms the booking. The notice for CP is saved in the same database, in the same step as the booking change, so either both are saved or neither is. PP then tries to deliver it after 10 seconds, 30 seconds, 1 minute and so on, up to ten times. When CP comes back, it receives the notice with the same ID it would have had the first time, so a repeated delivery is ignored rather than processed twice. The same holds for refund results.
Why this design gives it: the notice and the change it reports cannot drift apart, because they are written together (R3). Sending first and saving afterwards was rejected, because any failure in between would lose the notice.

**2. One backend copy can fail without stopping bookings. Architecture: two backend instances on Render (S04, R8).**
*When* one backend instance crashes in the middle of the day, *our system* keeps serving the receptionist and CP. Render sends the next requests to the other instance, which runs the same code against the same databases. The receptionist stays signed in, because sign-in data lives in Redis and PostgreSQL, not in the instance's memory (R8). Timed jobs, such as resending notices and checking refunds, keep running, because a shared lock (`shedlock`) lets whichever instance is alive take them over.
Why this design gives it: the backend keeps nothing in memory between requests, so the two instances are interchangeable.

## Limitations

**1. There is only one main database. Data model: the main database holds accounts, rooms and payment accounts (rationale §2).**
*When* the main database stops, *our system* can no longer sign anyone in, show rooms, run a search or make a price quote. Bookings that already exist are safe in the two booking databases, but almost no new work can start.
**Trade-off:** we accept it because the main database is small, read-mostly and shared by every module, and a second live copy would add setup and cost that the course scale does not need. **To reduce it later:** take a nightly backup of the main database, and if needed add a read-only copy so that sign-in and search keep working while the main copy recovers.

**2. Ratings depend on CP being up. Architecture: the Rating module keeps CP's ratings in Redis: cache for only 10 minutes (D13, D28).**
*When* CP is down for more than 10 minutes, *our system* still returns search results and event suggestions, but every provider whose cached rating has expired is shown with "No rating yet", and the event top two can only be ordered by the tie-break rules.
**Trade-off:** we accept it because CP owns the reviews and PP must not keep its own copy of the scores (PP-RATING-S01), and the SRS does not require live ratings. **To reduce it later:** when CP does not answer, show the last rating we received, marked as possibly out of date, instead of dropping it.

**Sources:** [entities rationale](../entities-rationale.md) §§1–2, 5.4, 4.16; [decisions](../decisions.md) D13, D20, D22, D28; [stretch goals](../stretch-goals.md) S04.
