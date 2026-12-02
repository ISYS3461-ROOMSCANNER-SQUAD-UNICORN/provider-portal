# S3 Search, Ratings & Events: Slides (#68)

Images to place in the shared deck (section S3), one per slide:

| Slide | Image | Covers |
|---|---|---|
| 1 | [s3-1-data-walkthrough.png](s3-1-data-walkthrough.png) | Diagram with walk-through path (M1-P02); tables in one line each |
| 2 | [s3-2-performance.png](s3-2-performance.png) | Quality: 2 advantages, 2 limitations (M1-P03) |

Diagram: the frontend container diagram from #65 (`docs/diagrams/frontend-container.drawio`) with the S3 path marked in orange: [s3-frontend-walkthrough.drawio](s3-frontend-walkthrough.drawio) (PNG next to it). If the deck template needs native text, copy the text below.

## Slide 1: Data and walk-through

**Tables S3 reads (it owns none):**

- `room_listing.search_text` + `room_amenity`: one indexed column for multi-field search; "any of" inside a filter, "all of" between filters (D10)
- `branch`, `city`, `provider_profile`: city match, one result per branch (D08)
- `booking` + `price_quote`: free rooms counted per date range, never stored (D11)
- Redis `rating:{id}`, `rating-stats:{id}`: CP's ratings, kept 10 min (D13, BE-M08)

**Speaker notes (about 1 minute):**

1. The receptionist opens the Ratings page in `features/ratings`.
2. The UI only renders. The hook asks for the statistics.
3. The service builds the request.
4. It calls `/api/v1` with the access token, through the Render router.
5. The Render router forwards it to one of the two backend instances. Inside the backend, the Rating module reads `rating-stats:{providerId}` from Redis; a hit replies at once, a miss calls CP's RATING-01 and keeps the answer for 10 minutes. We never recalculate ratings (PP-RATING-S01).
6. The hook caches the reply in `state/` and the page re-renders.

Search (walk-through (c) in the report) does not use our website: CP calls `/partner/v1`, so it belongs on the backend diagram. Search reads the tables on the right and gets ratings from the same Redis cache, with one RATING-02 call for any missing providers.

## Slide 2: Quality, Performance

| | Point | Example |
|---|---|---|
| + | Ratings fetched in bulk, cached 10 min | One RATING-02 call per search page instead of 20; none when Redis has them (D13, BE-M08) |
| + | Search hits one indexed column | `search_text` answers multi-field search; 20 results per chunk with a cursor (PP-SEARCH-M01/M02, D12) |
| − | Ratings can be 10 minutes old | CP does not tell us when a review changes, so search order and event top-two may lag (D13, D28) |
| − | Availability computed on every search | Rooms from the main database, counts from a booking database: two steps, no join, not cached (D11, D28) |

Source: [design-report-draft.md](../design-report-draft.md) §6.6.

## The two "why" questions we are most likely to be asked

**1. Why copy CP's ratings into Redis for 10 minutes, instead of asking CP every time or storing them in our database?**

- CP owns reviews and calculates the statistics, and we must not recalculate them (PP-RATING-S01). A copy in PostgreSQL would become a second truth.
- Asking CP every time means 20 calls for one search page. It is slow, and search breaks when CP is down.
- One RATING-02 call per page, kept 10 minutes, is fast and meets BE-M08. The SRS says ratings need no real-time updates (§2.7), so 10 minutes old is acceptable.
- If Redis is empty we call CP directly. If CP is also down, search still answers, with rating `null`.

**2. Why don't we cache the search results as well?**

- A result depends on the dates, the filters and live availability. Availability changes with every quote and booking (D11), so a cached page would often show rooms that are already taken.
- The slow part, the ratings from CP, is already cached. The rest is one indexed `search_text` column plus a count in a single booking database.
- The cost is on slide 2: availability is computed on every search (D28).

## Choices made (per "If unsure" on #68)

- **Walk-through on the frontend diagram is the ratings page**, because search enters from CP and never touches our website. The search path is shown as the dashed `/partner/v1` arrow and is written up as walk-through (c).
- **D08 (still pending):** slides use the recommendation, one search result per branch.
