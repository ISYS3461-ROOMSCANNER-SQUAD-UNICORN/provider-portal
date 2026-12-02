# Sprint 1 Review and Retrospective (Milestone 1)

**Team:** Provider Portal (PP) · **Sprint:** up to Milestone 1 (due Thu 4 Dec 2026) · **Prepared:** 29 Nov 2026, updated 2 Dec 2026, draft · **Ticket:** #48
**Status:** DRAFT. Numbers are from the board on 2 Dec. `[UPDATE 3 Dec]` marks what must be refreshed before submission. `[TEAM]` marks what the team fills in together.

## 1. Sprint Goal

Deliver the Milestone 1 design: the data model, the six C4 diagrams plus the system context diagram, the design report, the API contract with the Customer Portal (CP), and the teamwork records (M1-D01, M1-D02).

## 2. Review: What Was Finished

**Team decisions:** 29 of 31 integration decisions (D01–D31) were agreed on 22 Nov. D08 (branches in search) was settled at the CP meeting on 28 Nov and closed. D16 (rating percentage) is waiting for CP to confirm. `[UPDATE 3 Dec]`

**Shared work:**

| Item | Ticket | State on 2 Dec |
|---|---|---|
| Data model session and source of truth (`entities-rationale.md`, ER diagram) | #44 | Done (27 Nov) |
| Final proposal sent to CP | n/a | Sent 26 Nov |
| System context diagram | n/a | Done |
| API contract update to v0.4 | #43 | Published 2 Dec, two days late; all five slices merged |
| Design report assembly | #45 | First PDF built (PR #108); rebuild after the last sections merge |
| Slides | #46 and slice slide tickets | Dropped 2 Dec: we present from the report and diagrams |
| Practice run | #47 | Due 3 Dec |
| Submission | #49 | Due 4 Dec |

**Per slice** (each slice has five tickets: tables, contract, diagram, walk-through, quality; the slide tickets were closed on 2 Dec):

| Slice | Owner | Merged | In review | `[UPDATE 3 Dec]` |
|---|---|---|---|---|
| S1 Accounts, Security & PMS | LAnh-Huy | contract #51 | tables #50, container diagram #52, walk-through #53, security #54 | |
| S2 Rooms, Branches & Discounts | s4053653 | contract #57 | tables #56, Property diagram #58, walk-through #59, maintainability #60, extensibility #61 | |
| S3 Search, Ratings & Events | XwolveX | frontend container #65, walk-through #66, performance #67, contract #64, S3 slide images #68 | tables #63 | |
| S4 Booking | quangdong26 | tables #69, contract #70, Booking diagram #71, Bookings diagram #72, scalability #74 | walk-through #73 | |
| S5 Payments & Cancellation | billybean93 | contract #77, walk-through #79 | tables #76, Payment diagram #78, resilience #80 | |

**Design changes made during the sprint:**

- **Hosting moved to Render** (29 Nov). Render gives every service HTTPS and spreads requests across the two backend copies, so we dropped our own front-door server (D22, A17).
- **Logos and room images moved to Cloudflare R2** (29 Nov), because two backend copies on Render cannot share a disk (A09).
- **No slides** (2 Dec). Slides are optional (M1-P04); we present straight from the design report and the diagrams and spend the time on reviews.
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

- The API contract v0.4 was published on 2 Dec, two days after the date promised to CP, because three slices opened their contract work late.
- On 2 Dec, 14 report sections were still in review, and the report PDF can only be rebuilt once they merge.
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
