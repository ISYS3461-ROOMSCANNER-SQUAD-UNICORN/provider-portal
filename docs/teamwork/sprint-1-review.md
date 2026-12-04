# Sprint 1 Review and Retrospective (Milestone 1)

**Team:** Provider Portal (PP) · **Sprint:** up to Milestone 1 (due Fri 4 Dec 2026) · **Prepared:** 29 Nov 2026, updated 4 Dec 2026 · **Ticket:** #48
**Status:** Final numbers from the board on 4 Dec (all report pull requests merged).

## 1. Sprint Goal

Deliver the Milestone 1 design: the data model, the six C4 diagrams plus the system context diagram, the design report, the API contract with the Customer Portal (CP), and the teamwork records (M1-D01, M1-D02).

## 2. Review: What Was Finished

**Team decisions:** all 31 integration decisions (D01–D31) are closed. 29 were agreed on 22 Nov; D08 (branches in search) and D16 (rating percentage, by star group) were settled at the CP meeting on 28 Nov.

**Shared work:**

| Item | Ticket | State on 2 Dec |
|---|---|---|
| Data model session and source of truth (`entities-rationale.md`, ER diagram) | #44 | Done (27 Nov) |
| Final proposal sent to CP | n/a | Sent 26 Nov |
| System context diagram | n/a | Done |
| API contract update to v0.4 | #43 | Published 2 Dec, two days late; all five slices merged. D16 rule added 4 Dec |
| Design report assembly | #45 | First version 3 Dec (PR #108). Rewritten after review rounds on 4 Dec (PRs #115, #117): 41-page PDF with cover, contents, references and the squad data model |
| Slides | #46 and slice slide tickets | Dropped 2 Dec: we present from the report and diagrams |
| Practice run | #47 | Due 3 Dec |
| Submission | #49 | Due 4 Dec |

**Per slice** (each slice has five tickets: tables, contract, diagram, walk-through, quality; the slide tickets were closed on 2 Dec):

| Slice | Owner | Merged |
|---|---|---|
| S1 Accounts, Security & PMS | LAnh-Huy | tables #50, contract #51, backend container diagram #52, walk-through #53, security #54 |
| S2 Rooms, Branches & Discounts | s4053653 | tables #56, contract #57, Property diagram #58, walk-through #59, maintainability #60, extensibility #61 |
| S3 Search, Ratings & Events | XwolveX | tables #63, contract #64, frontend container #65, walk-through #66, performance #67, S3 slide images #68 |
| S4 Booking | quangdong26 | tables #69, contract #70, Booking diagram #71, Bookings diagram #72, walk-through #73, scalability #74 |
| S5 Payments & Cancellation | billybean93 | tables #76, contract #77, Payment diagram #78, walk-through #79, resilience #80 |

**Design changes made during the sprint:**

- **Hosting moved to Render** (29 Nov). Render gives every service HTTPS and spreads requests across the two backend copies, so we dropped our own front-door server (D22, A17).
- **Logos and room images moved to Cloudflare R2** (29 Nov), because two backend copies on Render cannot share a disk (A09).
- **No slides** (2 Dec). Slides are optional (M1-P04); we present straight from the design report and the diagrams and spend the time on reviews.
- **Data model review** (27 Nov): the activation link became two fields on the account, and a refund now links to its quote so a customer can be repaid even when the booking failed.
- **CP meeting:** CP keeps a cached copy of bookings, cleared by our BOOK-04 notices (with a 10-minute safety expiry), so notices must be sent straight away.

## 3. Retrospective

### What worked

- **Deciding early.** Writing every open question as a numbered decision (D01–D31) with a recommendation let the team settle 29 of them in one session (22 Nov).
- **One source of truth.** `entities-rationale.md` gave every slice the same table and column names, which made reviews faster.
- **Small, fixed-format tickets.** Every ticket has the same parts (Summary, Read first, Make, Must include, Not in scope, If unsure), so owners could work without waiting for meetings.

### Barriers

- **Slow replies from CP.** We sent our proposal as final with a reply deadline, so work could continue.
- **Late infrastructure change.** Moving to Render on 29 Nov meant updating decisions, diagrams and walk-throughs that already mentioned the old front-door server.
- **Uneven progress.** Two slices had not started most of their tickets by 29 Nov, three days before reviews were due.

### Risks for the submission

- The API contract v0.4 was published on 2 Dec, two days after the date promised to CP, because three slices opened their contract work late.
- Reviews were the bottleneck: on 2 Dec, 14 report sections were still in review. The last ones merged on the night of 3–4 Dec; two diagrams (#99, #101) had their final small fixes made by billybean93 so the report could be rebuilt in time.
- **Stand-up records:** TW-S04 asks for at least two per week. Week 4 has two (#42), week 5 has three (#82) and week 6 has one so far (#111). They were uploaded as files on one ticket per week rather than one ticket per stand-up.

### Improvements for Sprint 2 (Milestone 2)

1. **Two stand-ups every week,** each uploaded to the board within 24 hours, with did / do / blocks for every member.
2. **Move your own card** when you open a branch or a pull request; the board does not move cards by itself.
3. **Open a draft pull request on the first day** of a ticket, so others can see progress early.
4. **Review within one day,** and request the reviewer named on the ticket when opening a pull request.
5. **Confirm hosting and tools before drawing diagrams,** to avoid redrawing.

## 4. Session With the Lecturer (TW-S05)

No separate minutes were kept of a squad session with the lecturer. What the lecturer settled during the sprint:

- **30 Nov:** search results need no ratings or comments from PP; CP adds its own. Recorded in the 2 Dec minutes and applied in contract v0.5 (SEARCH-01).
- **4 Dec:** Render services are accepted as the separate machines of DEP-M01 (report section 4.8).

Still waiting for the lecturer: our reading of ARCH-D02 (the two selected modules together reach CP and PayPal) and of PP-SEARCH-M01's "OR semantics" (report open items 3 and 9).
