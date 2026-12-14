# S3 Ratings: actions and flows

The receptionist only reads ratings. Customer Portal (CP) owns the reviews and calculates every number; PP shows CP's answer and never recalculates it (PP-RATING-S01, PP-RATING-M01). PP keeps CP's answer for 10 minutes (`rating-stats:{providerId}`, see `docs/report/s3-data.md`).

**Search and events have no PP screens.** Search (PP-SEARCH-S01..S03, M01, M02) and event top two (PP-EVENT-S01, S02, M01) are partner APIs: CP calls PP and shows the results on CP's own pages. The receptionist never sees them, so there is nothing to mock here. The trace is in `docs/report/s3-walkthrough.md`.

| # | Receptionist action | Requirement | Page (mock file) | URL path |
|---|---|---|---|---|
| A1 | View rating statistics (Overall, Service, Friendliness, Room) | PP-RATING-S01, PP-RATING-M01 | `ratings.html` | `/ratings` |
| A2 | Compare feedback options by star group (1–2, 3, 4–5) | PP-RATING-M01 | `ratings.html` | `/ratings` |
| A3 | Read comments, filter by property or stars, page through | PP-RATING-S01 | `ratings.html` | `/ratings` |
| A4 | See "No reviews yet" when there are no reviews | PP-RATING-S01 | `ratings.html?state=empty` | `/ratings` |
| A5 | Open ratings while CP is down | PP-RATING-S01 (resilience, rationale §10) | `ratings.html?state=cached`, `ratings.html?state=error` | `/ratings` |

## A1. View rating statistics
**Start:** any page in the app.
1. Click **Ratings** in the sidebar → skeleton cards show while PP asks CP (`?state=loading`).
2. Four cards appear: **Overall 4.3 / 5** from 128 reviews, **Service 4.5**, **Friendliness 4.6**, **Room 3.9**, each with stars and a bar.
3. Next to them, **Reviews by stars** shows how many reviews gave 5, 4, 3, 2 and 1 star (70, 32, 14, 8, 4) and the share of each.
**End:** Ratings page, "With data" state. The subtitle says figures may be up to 10 minutes old.
**If it goes wrong:** CP doesn't answer → see A5.

## A2. Compare feedback options by star group
**Start:** Ratings page, With data.
1. The **Feedback options by star group** card opens on **4–5 ★**. For Service, Friendliness and Room it shows how many reviews gave that star group, the two preset options and **No option picked**, each with a count and a percentage (for example Good location 65 · 58%).
2. Click **3 ★** → the same three blocks show the 3-star options (for example Room: Small room 9 · 50%, Noisy 6 · 36%).
3. Click **1–2 ★** → the low-score options (for example Service: Slow response 5 · 83%).
4. Read the note: the count is how many reviews picked the option; the percentage is out of the reviews in that group (D16), and customers can pick none, one or both options, so a group doesn't add up to 100%.
**End:** still on Ratings, chosen group highlighted.
**If it goes wrong:** nothing to go wrong here; the numbers are already loaded.

## A3. Read comments
**Start:** Ratings page, With data.
1. Scroll to **Comments** → newest first: name, stars, branch, room stayed in, date, the comment, the options they picked, and their Service / Friendliness / Room scores.
2. Pick a branch in **All properties** (New York Midtown or Toronto Harbourfront) or a star count in **All stars** → the list narrows.
3. Click **Next** → the next 3 comments. "Showing 1–3 of 128 comments" updates.
**End:** reading comments; nothing is changed (no replies in PP).
**If it goes wrong:** CP fails while paging → the error alert from A5 shows above the list.

## A4. See "No reviews yet"
**Start:** any page; the hotel has no reviews on CP yet.
1. Click **Ratings** → loading skeleton.
2. CP answers with zero reviews → a star icon, **No reviews yet**, and "Statistics and comments appear here after the first review."
**End:** empty state (`ratings.html?state=empty`). No action button: the receptionist can't create reviews.
**If it goes wrong:** same as A5.

## A5. Open ratings while CP is down
**Start:** any page; CP isn't responding.
1. Click **Ratings** → loading skeleton.
2. **PP still has CP's answer from the last 10 minutes:** a yellow alert says "Customer Portal isn't responding. Showing ratings saved at 10:42." and the full page shows below it (`?state=cached`).
3. **Nothing saved:** a red alert says "Couldn't load ratings. Customer Portal isn't responding right now. Try again in a few minutes." with a **Try again** button, and the page shows **Ratings unavailable right now** below it, not "No reviews yet", because the hotel may have ratings (`?state=error`). It never shows a crash page.
4. Click **Try again** → loading skeleton, then data if CP is back, or the same alert if not.
**End:** Ratings page with old numbers, or the alert with "Ratings unavailable right now".
**If it goes wrong:** this flow *is* the error path.
