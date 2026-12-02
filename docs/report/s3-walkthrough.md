# S3 Search, Ratings & Events: Feature Walk-Through

One trace for M1-P02: a customer searches in the Customer Portal, the results come back with ratings, then a Premium customer favourites an event and PP pushes the top two over the live connection. Tables and Redis keys are explained in [s3-data.md](s3-data.md).

**Box names** come from the [frontend container diagram](../diagrams/frontend-container.drawio.png) (Backend, reached through Render) and, inside the Backend, from the module list in the design report §4.1 (Search, Rating, Event, Property, Profile, Booking) and the stores in the rationale §2 (Main database, Booking database: Canada, Redis: cache). Search, Rating and Event have no component diagram (A15), so inside a module the trace follows the layer rule: partner controller → service → repository (BE-M02).

**Example:** a customer looks for a hotel with Free WiFi in Toronto, Canada, from 10 to 12 March 2027.

## A. Search with ratings (SEARCH-01, RATING-02)

1. The customer fills in CP's search page and clicks **Search**. CP's page → hook → service → CP's backend. These boxes are on CP's diagrams: our website is not involved.
2. **CP → PP, SEARCH-01** [REST, HTTPS]: `POST /partner/v1/providers/search` with CP's signed pass (D21). Body: `city` Toronto, `country` `CA`, `keyword` "wifi", `providerTypes` [`HOTEL`], `services` [`FREE_WIFI`], `checkIn` 2027-03-10, `checkOut` 2027-03-12, `cursor` null, `limit` 20.
3. **Render → Backend** [REST, HTTPS]: Render sends the request to one of the 2 backend copies (D22, S04). The common partner-pass check accepts it on the `/partner/v1` path (A06).
4. **Search module: partner controller** checks the request (dates, `limit` ≤ 50) and hands it to the **Search service**.
5. **Search service → Property** (room search) → Property repository → **Main database**. Reads `room_listing.search_text` for "wifi", `room_amenity` for `FREE_WIFI`, `branch` and `city` for Toronto; reads `provider_profile.category` = `HOTEL` through **Profile**. Values inside one filter combine with OR, different filters with AND (D10). One result row per branch (D08). Nothing is written.
6. **Search service → Booking** (availability) → Booking repository → **Booking database: Canada**, chosen by the branch's country (D27). For each room: `quantity` − `room_quantity` of overlapping `booking` rows in `PENDING` or `CONFIRMED` − `room_quantity` of overlapping `price_quote` holds with no `consumed_at` and a future `expires_at` (D11). The checkout day is free. Nothing is written.
7. **Search service → Rating**: "ratings for the providers of these results" (up to 20 results, one per branch; a provider with two matching branches is asked for once).
8. **Rating service → Redis: cache**, reads `rating:{providerId}` for each provider. **Hit:** provider-12 was cached 4 minutes ago, so its rating is used and CP is not asked.
9. **Miss:** provider-13 is not in the cache. **PP → CP, RATING-02** [REST, HTTPS]: `POST /partner/v1/rating-summaries/batch` with every missing ID in one call (at most 50), signed pass. CP returns `overallRating` and `reviewCount` for each; a provider with no reviews comes back as `null`, 0.
10. **Rating service → Redis: cache**, writes `rating:{providerId}` for each answer, `null` ones included, each kept 10 minutes (D13, BE-M08).
11. **Search service** builds up to 20 results, one per branch (D08), each with provider and branch details (name, type, city, logo, `overallRating`, `reviewCount`, starting price, amenities, `availableRoomQuantity`, room types) and a `nextCursor`. No review comments (D14).
12. **Backend → Render → CP** [REST, HTTPS]: `200` with the results. CP shows the list.
13. The customer scrolls. **CP → PP, SEARCH-01** again with `cursor` = `nextCursor` (D12). Steps 3–12 repeat for the next 20; most ratings are now hits. On the last page `nextCursor` is `null`.

## B. Event top two over the live connection (EVENT-01, EVENT-02)

14. Already open: **CP's backend → Render → Backend** [Socket: STOMP over WebSocket] at `wss://{provider-backend-host}/partner/v1/live`. CP signs in with its pass in the STOMP `CONNECT` frame and subscribes to `/topic/event.recommendations`. PP runs this connection (D23, contract §5.13).
15. A Premium customer favourites "Toronto Winter Festival" in CP. CP checks Premium and saves the favourite in its own database.
16. **CP → PP, EVENT-01** [REST, HTTPS]: `POST /partner/v1/events/recommendation-requests` with `eventId`, `eventName`, `city` Toronto, `country` `CA` and the event dates.
17. **Render → Backend → Event module: partner controller → Event service.** PP replies `202 Accepted` with `accepted: true` and a `requestId` [REST]. Nothing is saved.
18. **Event service → Property and Profile** → **Main database**: branches in Toronto (`branch`, `city`), their `provider_profile` (`category`, `logo_path`) and the cheapest `room_listing.price_per_night` per branch.
19. **Event service → Rating → Redis: cache**: `rating:{providerId}` for each candidate. Most are hits from step 10; any miss goes to CP with RATING-02 and is cached as in steps 9–10.
20. **Event service** ranks: higher rating, then more reviews, then the provider that joined PP first. Providers with no reviews rank last. It keeps 0, 1 or 2 (D24). The top two give one branch per provider (D08): if a provider has several branches in Toronto, it sends the one with the cheapest room.
21. **PP → CP, EVENT-02** [Socket: STOMP] on topic `/topic/event.recommendations`, with the same `requestId`: each result in the same format as a search result, including name, type, logo URL, overall rating and price per night. No customer details. With two backend copies, the message goes through Redis publish/subscribe (`live:event-suggestions`) to the copy that holds CP's connection (rationale §2.1, still a proposal).
22. CP matches the `requestId` and shows an in-app notification to the customers who favourited the event.

**Last thing saved:** the Redis: cache entries in step 10. S3 writes no PostgreSQL rows ([s3-data.md](s3-data.md)).

## What can go wrong

- **The customer picks a check-out date before the check-in date** (12 → 10 March). At step 4 the Search partner controller rejects the request before any database is read. PP replies `400` with `code` `VALIDATION_FAILED`, the wrong field (`checkOut`) and a `correlationId` (D26, contract §3.5). CP shows "Check-out must be after check-in" next to the date field, and no search runs.
- **Not an error: CP is down at step 9 and the cache is empty.** Search still answers, with `overallRating` `null` (rationale §10, proposal). The customer sees "No rating yet" instead of an error page.

## Choices written on #66 (per "If unsure")

- D08 was settled at the CP meeting on 28 Nov: one result per branch.
- D24 tie-break was settled at the same meeting: after rating and review count, the provider that joined first.
- Event connection details (address, topic, sign-in, `202` reply) follow the S3 contract update (#64).
- The backend container diagram is not merged yet, so module and store names come from the design report §4.1 and the rationale §2. Rename here if the diagram uses different words.
