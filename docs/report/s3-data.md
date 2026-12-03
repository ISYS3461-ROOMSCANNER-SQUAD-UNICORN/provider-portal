# S3 Search, Ratings & Events: Data Model

S3 covers search, filters, paging, the rating fetch with its 10-minute copy, the rating statistics page, and the event top two over the live connection (M1-D01, M1-P01). **Search, Rating and Event own no PostgreSQL tables.** They read other modules' tables through those modules' interfaces, and Rating owns one Redis cache. Names match the [ER diagram](../diagrams/entities-erd.drawio.png).

## The three modules

**Search** (SRS §2.5: PP-SEARCH-S01/S02/S03, PP-SEARCH-M01/M02) answers CP's SEARCH-01/02/03. It reads `room_listing.search_text`, `room_listing` (`bed_type`, `price_per_night`, `quantity`) and `room_amenity` through **Property**; `branch` and `city` through **Property** for the city match; `provider_profile` (`category`, `logo_path`) through **Profile**; the active package through **Discount**; overall rating and review count through **Rating**; and the free-room count through **Booking**. It owns no tables because every fact it shows already has an owner. A search copy of room data would have to be kept in step with Property on every edit (rationale §3).
*Choice:* one result row per branch, so the city and the rooms always come from the right building (D08, recommendation; still pending). *Rejected:* one row per provider with a list of branches, which makes prices and availability per branch hard to show.

**Rating** (SRS §2.7: PP-RATING-S01, PP-RATING-M01; also PP-SEARCH-S02 and PP-EVENT-S02) gets numbers from CP: RATING-02 for many providers at once (search, event top two) and RATING-01 for the receptionist's statistics page. It owns no tables because CP owns the reviews and calculates the statistics, and PP must not recalculate them (PP-RATING-S01). It owns the Redis cache below.
*Choice:* one batch request per page, kept 10 minutes (D13). *Rejected:* one request per provider every time, which means 20 calls per search page and a broken search whenever CP is down.

**Event** (SRS §2.10: PP-EVENT-S01/S02, PP-EVENT-M01) receives EVENT-01 from CP, finds providers in the event's city through **Property** and **Profile**, ranks them with ratings from **Rating**, and pushes the top 0, 1 or 2 as EVENT-02 over WebSocket/STOMP with the same request ID (D23, D24). Price per night is the cheapest `room_listing.price_per_night` at that branch. It owns no tables because CP owns events and favourites (PP-EVENT-S01), and nothing about a request needs to be kept once the message is sent.
*Choice:* CP sends a normal request, PP replies "accepted", then pushes the answer over a connection that PP runs (D23). *Rejected:* replying on the same socket message, which needs Socket.IO and Spring has no official support for it.

## How search reads the tables

- **Words and filters (D10):** typed words are matched against `room_listing.search_text`, one indexed column built from room name, bed type, amenity names, provider name, category and city (PP-SEARCH-M01). Values inside one filter combine with OR (Hotel or Resort), and different filters combine with AND (and has `FREE_WIFI` in `room_amenity`). This matches the SRS example "Single Bed Free WiFi Homestay".
- **City:** `branch.city_id` → `city`. Cities are a fixed list, so "Montréal" and "Montreal" match (D09).
- **Paging (D12):** 20 results per chunk with a "next page" token, at most 50.
- **Comments are not returned (D14).** CP already holds them, so sending them CP → PP → CP is a wasted round trip.

## How "available rooms" is worked out (D11)

Free rooms for the dates asked = `room_listing.quantity` − `room_quantity` of every `booking` with `status` `PENDING` or `CONFIRMED` whose `check_in`–`check_out` overlaps − `room_quantity` of every `price_quote` that is still a live hold (no `consumed_at`, `expires_at` in the future) and overlaps. The checkout day is free. The count runs in the one booking database for the branch's country (D27), through Booking's interface. It is calculated, never stored, because it depends on the dates asked: a stored number would be wrong for every other range.
*Rejected:* a row per room per night. It is a second copy of what bookings and holds already say, and it could not be saved in the same transaction as the booking (rationale §4.8).

## The rating cache (Redis: cache, owned by Rating)

| Key | One entry holds | Life |
|---|---|---|
| `rating:{providerId}` | Overall rating and review count from RATING-02. Providers with no reviews are cached as `null`, 0, so we don't keep asking. | 10 min |
| `rating-stats:{providerId}` | The full statistics page from RATING-01: overall, Service, Friendliness, Room, and preset feedback counts and percentages | 10 min |

- **Why 10 minutes (D13, D28, BE-M08):** the SRS says rating displays need no real-time updates (§2.7). CP does not tell us when a review changes, so entries simply expire. There is no other invalidation.
- **Why flushing it never logs anyone out:** it is a separate Redis instance from Redis: login, which holds the token blacklist and lockouts. A flush only costs one more call to CP. If the cache is empty and CP is down, search still answers, with rating `null` (rationale §10).
- **Only ratings are cached (D28).** Search results depend on dates, filters and live availability, so a cached page would often be wrong.

## Why we store no ratings, reviews or events in PostgreSQL

| Thing | Where it really is | Why not in our database |
|---|---|---|
| Reviews, ratings, rating statistics | CP; a 10-minute copy in Redis | PP-RATING-S01/M01: PP must use CP's results. A stored copy would be a second truth. |
| Events and favourites | CP | PP-EVENT-S01: PP does not take over event administration. |
| Event requests | Only in the EVENT-02 message | The request ID is copied into the message; nothing is needed afterwards. |
| Available quantity | Calculated | Depends on the dates asked (D11). |

## Choices written on #63 (per "If unsure")

- **D08** (branches in search) was settled at the CP meeting on 28 Nov: one result per branch, as this page says. **D16** (rating percentage) was settled at the same meeting: CP calculates each preset option's percentage out of the reviews in that option's star group, because only those reviewers saw the option. Neither changes a table; D16 only changes the numbers inside the cached answer.
- **Data model session (#44):** comments there proposed renaming `room_id` to `room_listing_id`. No acceptance was recorded, so this page keeps the current ER names. Update it if that change is agreed.

Sources: [PP SRS](../ProviderPortalSRS_v1.0.pdf) §§2.5, 2.7, 2.10; [rationale](../entities-rationale.md) §§2, 2.1, 3, 4.6–4.10, 6, 8, 10; [decisions](../decisions.md) D08, D10–D14, D16, D23, D24, D27, D28.
