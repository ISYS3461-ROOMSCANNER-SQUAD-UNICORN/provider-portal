# Sprint 1 Review and Retrospective (Milestone 1)

**Team:** Provider Portal (PP) · **Sprint:** up to Milestone 1 (due Thu 4 Dec 2026) · **Prepared:** 29 Nov 2026, draft · **Ticket:** #48
**Status:** DRAFT. Numbers are from the board on 29 Nov. `[UPDATE 3 Dec]` marks what must be refreshed before submission. `[TEAM]` marks what the team fills in together.

## 1. Sprint Goal

Deliver the Milestone 1 design: the data model, the six C4 diagrams plus the system context diagram, the design report, the API contract with the Customer Portal (CP), the slides, and the teamwork records (M1-D01, M1-D02).

## 2. Review: What Was Finished

**Team decisions:** 29 of 31 integration decisions (D01–D31) were agreed on 22 Nov and closed on the board. D08 (branches in search) and D16 (rating statistics) were settled at the latest meeting with CP and are waiting to be closed. `[UPDATE 3 Dec]`

**Shared work:**

| Item | Ticket | State on 29 Nov |
|---|---|---|
| Data model session and source of truth (`entities-rationale.md`, ER diagram) | #44 | In progress |
| Final proposal sent to CP | n/a | Sent 26 Nov |
| System context diagram | n/a | Done |
| API contract update to v0.4 | #43 | 2 of 5 slice parts in review |
| Design report assembly | #45 | Not started |
| Slide deck template | #46 | Template ready; final pass due 2 Dec |
| Practice run | #47 | Due 3 Dec |
| Submission | #49 | Due 4 Dec |

**Per slice** (each slice has six tickets: tables, contract, diagram, walk-through, quality, slides):

| Slice | Owner | Done or in review | Still open | `[UPDATE 3 Dec]` |
|---|---|---|---|---|
| S1 Accounts, Security & PMS | LAnh-Huy | none | #50, #51 in progress; #52–#55 not started | |
| S2 Rooms, Branches & Discounts | s4053653 | #56 (PR #89) | #57 in progress; #58–#62 not started | |
| S3 Search, Ratings & Events | XwolveX | #63, #65, #66, #67, #68 (PRs #84–#88) | #64 not started | |
| S4 Booking | quangdong26 | #69 (merged, PR #83), #70 (api-contract PR #2) | #71 in progress; #72–#75 not started | |
| S5 Payments & Cancellation | billybean93 | #76–#80 (PRs #90, #92–#94; api-contract PR #3) | #81 slides, due 2 Dec | |

**Design changes made during the sprint:**

- **Hosting moved to Render** (29 Nov). Render gives every service HTTPS and spreads requests across the two backend copies, so we dropped our own front-door server (D22, A17).
- **Logos and room images moved to Cloudflare R2** (29 Nov), because two backend copies on Render cannot share a disk (A09).
- **Data model review** (27 Nov): the activation link became two fields on the account, and a refund now links to its quote so a customer can be repaid even when the booking failed.
- **CP meeting:** CP keeps a cached copy of bookings, updated by our BOOK-04 notices, so notices must be sent straight away.

## 3. Retrospective

### What worked

- **Deciding early.** Writing every open question as a numbered decision (D01–D31) with a recommendation let the team settle 29 of them in one session (22 Nov).
- **One source of truth.** `entities-rationale.md` gave every slice the same table and column names, which made reviews faster.
- **Small, fixed-format tickets.** Every ticket has the same parts (Summary, Read first, Make, Must include, Not in scope, If unsure), so owners could work without waiting for meetings.
- `[TEAM]` add your own.

### Barriers

- **Slow replies from CP.** We sent our proposal as final with a reply deadline, so work could continue.
- **Late infrastructure change.** Moving to Render on 29 Nov meant updating decisions, diagrams and walk-throughs that already mentioned the old front-door server.
- **Uneven progress.** Two slices had not started most of their tickets by 29 Nov, three days before reviews were due.
- `[TEAM]` add your own.

### Risks for the submission

- The API contract v0.4 depends on all five slices merging by 30 Nov; three had nothing in the contract repository on 29 Nov.
- The backend container, Booking component and both frontend component diagrams were not finished on 29 Nov.
- **Stand-up records:** TW-S04 asks for at least two per week on the board. The board shows one per week (#42 week 4, #82 week 5).
- `[TEAM]` add your own.

### Improvements for Sprint 2 (Milestone 2)

1. **Two stand-ups every week,** each uploaded to the board within 24 hours, with did / do / blocks for every member.
2. **Move your own card** when you open a branch or a pull request; the board does not move cards by itself.
3. **Open a draft pull request on the first day** of a ticket, so others can see progress early.
4. **Confirm hosting and tools before drawing diagrams,** to avoid redrawing.
5. `[TEAM]` add your own.

## 4. Session With the Lecturer (TW-S05)

`[TEAM]` Date, who attended, and the main points from the squad session the lecturer runs in the week before submission.
