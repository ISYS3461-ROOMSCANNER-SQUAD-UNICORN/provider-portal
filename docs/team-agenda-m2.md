# PP Team Agenda: Milestone 2 Kick-off

**Team:** Provider Portal (PP)
**Prepared:** 10 Dec 2026
**For:** the next team session (1 hour). Led by Duc Anh. Dong takes notes.
**Milestone 2 is due:** Wed 13 Jan 2027, 18:00.

**Purpose:** after this session, everyone knows which cards are theirs, what order to do them in, what they're waiting on, and when each is due.

**The one picture to look at:**

![Milestone 2: who builds what, and when](diagrams/m2-responsibility-map.drawio.png)

Each row is one person. Read it left to right. Orange cards are shared pieces other people wait for, so they come first. All deployment goes through Duc Anh. Everything flows into the submission on the right. The editable file is [m2-responsibility-map.drawio](diagrams/m2-responsibility-map.drawio).

---

## Before the Session (30 minutes each, required)

The session is for decisions, not for reading aloud. Come having done this:

1. **Read sections A, B and C below.** They cover what Milestone 2 asks for, the plan, and what you're waiting on.
2. **Find your row in the picture.** Check your cards against your SRS sections (table below). Note anything missing.
3. **Write an hour estimate on each of your cards.** Put it in a comment on this doc's pull request, or bring it on paper.

| Slice | Owner | SRS sections in `ProviderPortalSRS_v1.0.pdf` |
|---|---|---|
| S1 Accounts, Security & PMS | Huy (LAnh-Huy) | 2.1 Registration, 2.2 Login, 2.3 Profile, 2.9 PMS |
| S2 Rooms, Branches & Discounts | Song An (s4053653) | 2.4 Rooms, 2.8 Discount packages |
| S3 Search, Ratings & Events | Lam (XwolveX) | 2.5 Search, 2.7 Ratings, 2.10 Events |
| S4 Booking | Dong (quangdong26) | 2.6 Reservations: booking side, PP-ROOM-M02 booking lists |
| S5 Payments & Cancellation | Duc Anh (billybean93) | 2.6 Reservations: money and cancel side |

### A. What Milestone 2 Asks For

- **No report this time.** The API contract is the only document.
- **The app runs deployed:**
  - frontend and backend kept apart, on more than one machine, all in Docker
  - Postgres and Redis run as Docker containers on our own rented servers (D32, 19 Dec)
  - Lam and Duc Anh handle deployment together
- **Real calls to and from CP.** At Medium we can't demo against fake CP data. A fake CP (B9) is only for our own testing.
- **Interview:** each person demos their own slice end to end, explains how the frontend and backend are built, and gives pros and cons with examples. The demo must not crash or give wrong results.
- **Teamwork records:**
  - a sprint review and retro at the end of each sprint
  - two stand-ups a week, posted within 24 hours
  - contribution declaration with GitHub evidence
  - zip on GitHub
  - peer reviews within 48 hours after the deadline

### B. The Plan

| Block | Dates | Goal |
|---|---|---|
| This week | 10–13 Dec | UI mocks, board cleanup, contract review |
| Sprint 1 | 14–20 Dec | Shared pieces done, hosting decided (D32: own rented servers), first features built. Lock the contract fields CP uses |
| Sprint 2 | 21–27 Dec (24–25 off) | All features built and deployed as they land |
| Sprint 3 | 28 Dec – 3 Jan (31 Dec–1 Jan off) | Joint test with CP, contract v1.0, every slice works with CP |
| Sprint 4 | 4–12 Jan | Lecturer review, demo data, bug fixing, practice run, submit |

**Card colours:**
- grey: setup and records
- orange: shared pieces
- blue: slice features (screen plus backend)
- dashed: stretch goal, only once your Medium work works with CP
- green: working with CP
- purple: deploy, demo and submit
- yellow: sprint review and retro

**Rough load, in build days:**

| Person | Build days | Plus |
|---|---|---|
| Duc Anh | about 9 | PM work and deployment |
| Huy | about 8 | — |
| Song An | about 8 | — |
| Lam | about 8 | — |
| Dong | about 7 | minutes |

### C. Shared Pieces: What You Wait On

| Card | Owner | What it gives you | Ready by |
|---|---|---|---|
| B3 Database tables | Duc Anh | Every table from the ERD, created automatically. After this, owners add their own table changes | Tue 15 Dec |
| B1 Docker compose | Duc Anh | One command runs the backend, frontend, 3 Postgres and Redis on your laptop | Tue 15 Dec |
| E1a Servers live | Lam + Duc Anh | The bare app runs on our rented servers. From here, every merged feature gets deployed | Lam sets (D32) |
| B6 Shared screen pieces | Lam | Buttons, inputs, the API helper, the login guard | Wed 16 Dec |
| B7 One error format | Song An | Every error looks the same to the screens and to CP | Wed 16 Dec |
| C1.2 Log in | Huy | Real login, which B6's login guard plugs into | Wed 16 Dec |
| C2.2 Rooms | Song An | Rooms exist, so bookings can be made | Thu 17 Dec |
| B4 Bookings split USA/CA | Dong | Bookings go to the right country database | Fri 18 Dec |
| B5 CP key check | Huy | Only CP can call our partner endpoints | Fri 18 Dec |
| B8 "Tell CP" queue | Duc Anh | Saves a notice with each change and retries until CP gets it | Fri 18 Dec |
| B9 Fake CP for testing | Dong | Lets us test CP calls before CP is live | Fri 18 Dec |
| C5.1 PayPal keys | Huy | Providers can be paid. PMS (C1.4) needs it | Sat 19 Dec |
| C5.2 Payment check | Duc Anh | Booking (C4.2) can check the customer paid | Sun 20 Dec |
| B2 Auto build and tests | Duc Anh | Every pull request is built and tested before merge | Sun 20 Dec |

- **Don't wait.** From Mon 14 Dec, start your screens with mock data and your backend on your own tables. Plug the shared pieces in when they land.
- **The price quote (C4.1) uses a fixed "no discount" until discounts (C2.5) land.**
- If something shared blocks you, post it on the card and in the stand-up straight away.

---

## Agenda

| # | Item | Time | Led by |
|---|---|---|---|
| 1 | Questions on the pre-read (A–C) | 5 min | Duc Anh |
| 2 | Your slice cards | 30 min | Each owner |
| 3 | Reviewers and card rules | 10 min | Duc Anh |
| 4 | API contract and CP dates | 10 min | Duc Anh |
| 5 | UI mock deadline | 5 min | Duc Anh |

---

### 1. Questions on the Pre-read (5 min)

**Cover:** questions only. Nobody reads A–C aloud.

**Decide:** nothing.

**Outcome:** everyone has found their row.

---

### 2. Your Slice Cards (30 min)

**Cover:** each owner has 6 minutes to:
- confirm, split or add cards
- give their estimates
- name anything they still need from someone else

| Owner | Cards | Due |
|---|---|---|
| **Duc Anh** | B3 Tables · B1 Docker compose | Tue 15 Dec |
| | B8 "Tell CP" queue | Fri 18 Dec |
| | C5.2 Check customer payment · B2 Auto build + tests · D0 Lock CP fields | Sun 20 Dec |
| | C5.3 Cancel makes a refund · C5.4 Refund job + tell CP | Sun 27 Dec |
| | E1a Servers live with Lam: backups, deploy and roll-back steps, tell CP (D32) | Lam sets |
| | E1c Two backend copies (stretch S04, taken 4 Dec) | After E1a |
| | D8 Joint test with CP | Tue 29 Dec |
| | D1 Contract v1.0 | Wed 30 Dec |
| | D6 S5 works with CP | Sun 3 Jan |
| | E3 Bug fixing day | Thu 7 Jan |
| | E1b Final deploy check | Fri 8 Jan |
| | E6 Declaration | Wed 13 Jan, 15:00 |
| | E7 Zip + submit | Wed 13 Jan |
| **Huy** | C1.1 Register + activate | Tue 15 Dec |
| | C1.2 Log in + lockout + login token | Wed 16 Dec |
| | B5 CP key check | Fri 18 Dec |
| | C5.1 Save + check PayPal keys | Sat 19 Dec |
| | C1.3 Profile + logo · C1.7 Log out + cancel token · C1.4 PMS $200 plan | Sun 27 Dec |
| | D2 S1 works with CP | Sun 3 Jan |
| | E2 Demo data | Tue 5 Jan |
| | C1.5 Refresh tokens · C1.6 Google sign-in (both stretch) | After D2 |
| **Song An** | B7 One error format · C2.1 Branches | Wed 16 Dec |
| | C2.2 Rooms + amenities | Thu 17 Dec |
| | C2.3 Room images (R2 storage) | Sun 20 Dec |
| | C2.4 Discount packages · C2.5 Pick a discount for a room · C2.6 Delete a room into the archive · C5.5 Cancel + refund screens | Sun 27 Dec |
| | D3 S2 works with CP | Sun 3 Jan |
| **Lam** | B6 Shared screen pieces | Wed 16 Dec |
| | C3.1 Search: text + filters · C3.2 Rating stats screen | Sun 20 Dec |
| | C3.4 Search: load more pages · C3.5 One provider's rooms · C3.3 Event top two (live link) · C3.6 Review eligibility for CP | Sun 27 Dec |
| | D4 S3 works with CP · D7 Redis caching | Sun 3 Jan |
| | E5 Practice demo run | Sat 9 Jan |
| | E1a Servers live with Duc Anh: servers, Docker, Caddy, HTTPS (D32) | Lam sets |
| **Dong** | B4 Bookings split USA/CA · B9 Fake CP | Fri 18 Dec |
| | C4.1 Price quote + 15-min hold | Sun 20 Dec |
| | C4.2 Book from CP | Tue 22 Dec |
| | C4.3 Approve booking · C4.4 Booking lists (newest pending first) + archive · C4.5 Rooms-in-use check | Sun 27 Dec |
| | D5 S4 works with CP | Sun 3 Jan |
| | E4 Lecturer review notes | Week of 4 Jan |
| | A10 Minutes | Ongoing |

**Notes:**
- Each card is about one day of work, covering one feature from the database to the screen. Split anything bigger.
- Pending bookings **never expire** (PP-BOOK-S02). Only the 15-minute quote hold expires.
- Login (C1.2) covers the encrypted login token and its own Redis (PP-LOGIN-M01/M04). Logout (C1.7) covers cancelling the token (PP-LOGIN-M03).
- Event top two (C3.3) uses the live socket link with CP (PP-EVENT-M01).

**Decide:**

- [ ] Each owner confirms their card list and estimates.
- [ ] Booking screens split: Dong takes the lists, details and approve. Song An builds the cancel and refund screens (C5.5) on Duc Anh's backend.

**Outcome:** a final card list per person, each card with an estimate. Duc Anh creates all of them on the board within 24 hours.

---

### 3. Reviewers and Card Rules (10 min)

**Cover:**

**Reviewers.** Each owner has one fixed reviewer, so nobody is overloaded:

| Owner | Reviewer | Why |
|---|---|---|
| Duc Anh | Dong | Bookings and payments are tightly linked |
| Dong | Duc Anh | Same |
| Huy | Song An | |
| Song An | Lam | |
| Lam | Huy | |

A shared piece (orange) gets one extra look from the person who waits on it most. They comment, but don't need to approve.

**Card rules.** These are marked. If 10% or more of Done cards skipped a step, the team fails the requirement.

- From Sprint Backlog on, every card has one owner, a reviewer, a deadline, an estimate and a checklist.
- **Development cards:**
  - Flow: In Progress → Review → Staging → Deployment → Done.
  - The checklist includes "Works in the deployed app on our servers".
  - Lam or Duc Anh deploys and moves cards through Deployment.
  - Once the servers are live (E1a), cards go to Deployment as soon as they pass Staging. Until then, cards that pass review and local checks stay in Staging. Move them to Done only when every box that applies is ticked.
- **Records cards** (A, D0, D1, E6, E7, minutes, retros) don't go through Deployment. They go to Documentation, then Done.
- Reply to every review comment. After merging, post the completion report on the card.
- **Stand-ups twice a week.** Each covers everyone's did, doing and blockers. Dong posts the minutes within 24 hours. Fill in your own part on SharePoint.
- **Sprint review and retro** (R1–R4) on the dates in the picture. Show what works, then what went well, what didn't, and one thing to change. Dong takes notes.

**Decide:**

- [ ] Agree to the reviewer pairs, or swap.
- [ ] Stand-up days. Suggestion: Monday and Thursday.
- [ ] Retro times for Sun 20 Dec, Sun 27 Dec, Sun 3 Jan and Tue 12 Jan.

**Outcome:** no invalid cards at the end.

---

### 4. API Contract and CP Dates (10 min)

**Cover:**

- **A9 Contract review (each owner, by Sun 13 Dec):** re-read the contract parts for your slice. Post on your card:
  - operations that are missing or not needed
  - fields that are wrong
  - why
- **D0 Lock CP fields (Sun 20 Dec):** freeze the fields of every endpoint CP uses, so CP can build against them while we build.
- **D1 Contract v1.0 (Wed 30 Dec):** the formal final version. The rule is "Friday two weeks before", which lands on **Fri 1 Jan**, a public holiday. We aim two days early.
- Every endpoint needs its JSON fields with their types. That's required at Medium. We also add an example JSON for each one; that part is a stretch goal we took.
- **CP readiness:** once our servers are live (E1a), CP can try our endpoints early. We need CP's endpoints live by Sun 27 Dec, so the joint test (D8) can run Tue 29 Dec.

**Decide:**

- [ ] Duc Anh asks the lecturer whether the contract date is Fri 1 Jan, or whether a semester break shifts the weeks.
- [ ] Duc Anh sends CP the dates: fields locked 20 Dec, their endpoints live 27 Dec, joint test 29 Dec.

**Outcome:** CP and the lecturer both have our dates by Mon 14 Dec.

---

### 5. UI Mock Deadline (5 min)

**Cover:**

- The week 7 meeting set Thu 10 Dec for the mocks.
- **What's done:** only S3 Ratings and the PMS screens exist, on Lam's branch `123-project-skeleton`, with no pull request yet. No slice folder or `functional_actions_flows.md` exists yet.
- **Each slice needs:**
  - a folder in `frontend/src/shared/mocks/`
  - `functional_actions_flows.md`: actions, requirement IDs, pages and URL paths, and the click-by-click flow
  - a wireframe or code mock for every screen

**Decide:**

- [ ] The new mock date.

**Outcome:** one mock date everyone can meet.

---

## After the Session

| Who | Does what | By |
|---|---|---|
| Duc Anh | Creates every agreed card with owner, reviewer, deadline, estimate and checklist | Within 24 h |
| Duc Anh | Emails CP and the lecturer the dates from item 4 | Mon 14 Dec |
| Dong | Posts these minutes on the week 7 minutes card | Within 24 h |
| Each owner | Moves their first Sprint 1 card to In Progress | Mon 14 Dec |

## Submission Timing (for later)

- **Repo public:** Wed 13 Jan, 09:00. Not before Tue 12 Jan 18:00, which is the 24-hour limit.
- **E6 Contribution declaration:** Wed 13 Jan, 15:00. It needs the GitHub report from the public repo.
- **Names file (in A8):** maps each full name to its GitHub username. None of our usernames contain a full name.
- **Zip:** on GitHub, and on Canvas too. The rules mention both.

## Open Questions

- **Contract date:** Fri 1 Jan, or later? Ask the lecturer.
- ~~**Server cost:** number of servers, provider, monthly cost and who pays.~~ Answered on #129: see [deployment-strategy.md](research/deployment-strategy.md).
