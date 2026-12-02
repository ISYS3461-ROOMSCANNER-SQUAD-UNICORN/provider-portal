# Quality: Performance

How fast the system answers the requests that happen most: CP's searches and the event top two (M1-P03). Two advantages and two limitations, each tied to a named part of the design. The same four points are on the S3 performance slide (#68).

## Advantages

**1. Ratings are fetched in bulk and kept 10 minutes. Architecture: Rating module, Redis: cache, RATING-02 (D13, D28, BE-M08).**
*When* a customer opens a search page of 20 results, one per branch (D08), *our system* reads `rating:{providerId}` from Redis: cache for the providers of those results and makes **one** RATING-02 call to CP for the ones that are missing, instead of up to 20 calls. When a second customer searches the same city within 10 minutes, CP is not called at all. The event top two (EVENT-02) reuses the same cache.
Why this design makes it fast: CP owns the ratings and we must not store or recalculate them (R5, PP-RATING-S01), so a short-lived copy in Redis is the only way to avoid asking CP every time (R6).

**2. Multi-field search hits one indexed column, and results come 20 at a time. Data model: `room_listing.search_text` (PP-SEARCH-M01, D10, D12).**
*When* a customer types "Single Bed Free WiFi Homestay", *our system* matches the typed words against one indexed `search_text` column that already holds the room name, bed type, amenity names, provider name, category and city, instead of searching the text of several tables. The filters (amenity, category, city) are then applied through `room_amenity`, `provider_profile`, `branch` and `city`, as in the walk-through (step 5). It returns the first 20 results with a next-page token, and CP asks for the next 20 only when the customer scrolls.
Why this design makes it fast: one index lookup per search, and no page ever carries more than 50 rows.

## Limitations

**1. Ratings can be up to 10 minutes old. Architecture: Rating module, Redis: cache (D13, D28).**
*When* a customer posts a review in CP, *our system* keeps showing the old rating in search results and may pick a different event top two until the cached `rating:{providerId}` expires, because CP does not tell us when a rating changes.
**Trade-off:** we accept it because the SRS says rating displays need no real-time updates (§2.7), and it saves up to 20 calls per search page. **To reduce it later:** shorten the life of each entry, or let CP send a "rating changed" notice so we delete that one key.

**2. Free rooms are counted on every search, in a second database, with no join. Data model: `room_listing` in the Main database, `booking` + `price_quote` in a booking database (D11, D27, D28).**
*When* a customer searches Toronto for 10–12 March, *our system* first reads the matching rooms from the Main database, then asks Booking to count overlapping bookings and live holds in Booking database: Canada. That is two steps with no join between them, and search results are not cached. Because Search owns no tables (R2), it also goes through the Property, Booking and Rating interfaces instead of one query.
**Trade-off:** we accept it because the count is always correct. A stored "rooms free per night" table was rejected: it would be a second copy of the bookings that cannot be saved in the same transaction (R3, rationale §4.8). **To reduce it later:** cache search results for one minute and drop them when a room or booking in that city changes (the option kept in reserve in D28).

Sources: [rationale](../entities-rationale.md) §1, §2.1, §3, §4.8; [decisions](../decisions.md) D10–D13, D27, D28; [S3 data model](s3-data.md).
