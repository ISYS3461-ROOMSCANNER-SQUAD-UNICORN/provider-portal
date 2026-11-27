# PP Team Agenda: Milestone 1 Handoff

**Team:** Provider Portal (PP)
**Prepared:** 26 Nov 2026
**For:** the team session on Thu 27 Nov 2026 (about 2 hours)
**Milestone 1 is due:** Thu 4 Dec 2026, 18:00. We submit by **noon**.

**Purpose:** after this session everyone knows what is decided, what they own, what "done" looks like and when it is due. Nobody should need to ask the scrum master what to do next.

**How to use this doc:**

- Read the "Before the session" list first. The session is for questions and decisions, not for reading aloud.
- Each item says what we cover, what we must decide, and what comes out of it.
- One person takes notes as comments on ticket G1 (data model session). Those comments are our record.

---

## Before the Session (30 minutes each)

| Read | Why |
|---|---|
| [entities-rationale.md](entities-rationale.md) §1–§3, then **your own tables** in §4–§5 | You will be asked to confirm your tables. |
| [decisions.md](decisions.md): the summary table at the end, plus D08 and D16 in full | We settle D08 and D16 in the session. |
| [api-contract-conflicts.md](api-contract-conflicts.md) | You will update your slice's part of the contract. |
| [team-workflow.md](team-workflow.md) §2 and the cheat sheet | How tickets, branches and pull requests work. |
| Your tickets on the [board](https://github.com/orgs/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/projects/1) | Come with questions. |

---

## Agenda

| # | Item | Time | Led by |
|---|---|---|---|
| 1 | Where we stand | 5 min | Scrum master |
| 2 | Stretch goals: what we take | 5 min | Scrum master |
| 3 | Data model walk-through | 40 min | Everyone |
| 4 | D08 and D16 | 20 min | S3 owner |
| 5 | Customer Portal: our proposal and the contract | 10 min | Scrum master |
| 6 | Slices and tickets | 15 min | Scrum master |
| 7 | Diagrams and the report | 10 min | Diagram owners |
| 8 | Working rules while the scrum master is away | 5 min | Scrum master |
| 9 | Dates and wrap-up | 10 min | Scrum master |

---

### 1. Where We Stand (5 min)

**Cover:**

- 29 of 31 decisions are made and closed on the board. D08 and D16 are open.
- Backend is a **modular monolith** (Spring Boot + Spring Modulith). Frontend is modularized components (React + Vite).
- Countries: USA and Canada. Prices in US dollars. PayPal in test mode.
- Customer Portal (CP) has been slow to answer, so we decide and they follow. They can ask for changes (item 5).

**Decide:** nothing.

**Outcome:** everyone has the same picture.

---

### 2. Stretch Goals: What We Take (5 min)

We take **every stretch goal except S05 (headless UI)**. See [stretch-goals.md](stretch-goals.md).

| Goal | What it means for us | Affects |
|---|---|---|
| S02 Ultimo teamwork | Every ticket has a checklist; fewer than 10% of Done tickets may be invalid. | Everyone, every ticket |
| S03 JSON examples | Every contract endpoint gets a request, a response and one error example. | Contract tickets |
| S04 Backup backend | Two copies of the backend behind the front-door server. The backend keeps nothing in memory. | S4, S1; container diagram |
| S06 Refresh tokens | Short access pass + longer refresh pass. | S1 |
| S07 Google sign-in | Register and log in with Google. | S1 |
| S09 Live receptionist updates | New bookings appear without a refresh. | S4 |
| ~~S05 Headless UI~~ | **Not doing.** Frontend diagrams stay at the Medium level. | |

**Decide:** nothing new. Confirm nobody starts S05.

**Outcome:** the diagrams and the report show these six items from the start.

---

### 3. Data Model Walk-Through (40 min)

The data model is group work. [entities-rationale.md](entities-rationale.md) is the source of truth: the ER diagram and the report must match it.

**Cover, in this order:**

1. **The 8 design rules (§1).** 5 minutes. If we agree on the rules, most tables follow.
2. **Where data lives (§2).** Main database, two booking databases (USA, Canada), two Redis, file volume. Why the split is by branch country.
3. **Who owns which table (§3).**
4. **Table by table (§4, §5).** The slice owner reads out the "why it exists" line and anything under "not stored, on purpose". The others try to break it.
5. **Changes from the first draft (§9).** Sixteen changes. The biggest:
   - notices to CP moved into the booking databases;
   - the discount link is its own table;
   - new tables for refresh tokens and job locks;
   - new table for the provider's PayPal account (the quote must say who CP pays);
   - from your review on 27 Nov: the activation link is two fields on the account instead of a table, and a payout links to its quote so a customer can be paid back even when the booking failed.

**Decide:**

- [ ] Each owner says "my tables are right" or names the change.
- [ ] Lockout length after 5 failed logins. Proposal: 15 minutes.
- [ ] The five open items at the end of `entities-rationale.md` §10 (live messages with two backend copies, second payout attempt, unsent notices, search when CP is down, login Redis restart). Each has a proposal; say yes or change it.
- [ ] Any field someone wants to add must name its requirement. No requirement, no field.

**Outcome:** agreed data model. Changes are written as comments on ticket G1, then made in `entities-rationale.md` first and the ER diagram second.

---

### 4. D08 and D16 (20 min)

Both are due Fri 28 Nov. Both block the S3 contract ticket.

**D08: how branches show in search.**

- Proposal: one result row per branch. Rooms are listed per branch. Ratings stay at provider level. Event top-two returns one branch per provider.
- Data model effect: none on tables; the search query groups by branch.

**D16: rating statistics.**

- Our draft: percentage = reviews that picked the option ÷ reviews **in that star group**.
- CP's proposal: ÷ reviews that **rated that subcategory**.
- These give different numbers. Pick one. CP calculates it either way; we only display it.

**Decide:**

- [ ] D08: accept the proposal, or name the alternative.
- [ ] D16: our formula or CP's.
- [ ] D14 (comments in search): keep "drop them", or follow CP's word-for-word reading of the SRS.

**Outcome:** #8 and #16 closed with a comment. S3 owner updates `decisions.md`.

---

### 5. Customer Portal: Our Proposal and the Contract (10 min)

**Cover:**

- The message to CP: a summary, our final proposal, and how they ask for changes (they must raise the point and arrange the meeting).
- [api-contract-conflicts.md](api-contract-conflicts.md): 10 conflicts, 9 gaps, 10 matches, 8 mistakes in the contract.
- Each slice owner updates their own sections of the contract. The S5 owner combines them into **v0.4** and sends it to CP.

**Decide:**

- [ ] Top-two tie-break: ours (older provider) or CP's (cheaper price).
- [ ] Who answers CP when the scrum master is away. Default: the owner of the slice the question is about.

**Outcome:** message sent to CP today. Contract v0.4 published by Sun 30 Nov.

---

### 6. Slices and Tickets (15 min)

Each person owns one slice from data to screen.

| Slice | Owner | Diagram | Quality to write up |
|---|---|---|---|
| **S1 Accounts, Security & PMS** | LAnh-Huy | Backend container | Security |
| **S2 Rooms, Branches & Discounts** | s4053653 | Frontend component: Property | Maintainability, extensibility |
| **S3 Search, Ratings & Events** | XwolveX | Frontend container | Performance |
| **S4 Booking** | quangdong26 | Backend component: Booking; frontend component: Bookings | Scalability |
| **S5 Payments & Cancellation** | billybean93 | Backend component: Payment | Resilience |

**Every owner has the same set of small tickets (1–3 hours each):**

1. Explain my tables.
2. Update my part of the API contract.
3. My diagram(s).
4. One feature walk-through.
5. My quality write-up (2 good points, 2 limits).
6. My slides.

**Group tickets:** data model session (today), design report assembly, slide deck, practice run, sprint review notes, submission.

**Every ticket has the same six parts:** Summary, Read first, Make, Must include, Not in scope, If unsure.

**Decide:**

- [ ] Anyone who wants to swap slices says so **now**. After today the owners are fixed.
- [ ] Reviewers are as listed on each ticket. Confirm nobody reviews their own work.

**Outcome:** every ticket in Sprint Backlog has an owner, a reviewer, a date and an estimate that the owner agrees with.

---

### 7. Diagrams and the Report (10 min)

**Cover:**

- **Drawing rules** (from the course example): draw.io for everything; blue = ours, grey = outside; every box has a name, a type with technology, and a one-line job; every arrow says what it carries and how (REST, Socket).
- **Already drafted:** ER diagram and system context diagram in `docs/diagrams/`. Report skeleton in [design-report-draft.md](design-report-draft.md), with `[PLACEHOLDER …]` wherever a slice must fill something in.
- **Six diagrams the course requires** (ARCH-D01 to D03): backend container, frontend container, two backend components (Booking, Payment), two frontend components (Bookings, Property).
- **Container diagrams need everyone:** each owner posts their slice's module and page list on the container-diagram tickets by Fri 28 Nov.

**Decide:** nothing.

**Outcome:** diagram owners know what to draw and where it is saved.

---

### 8. Working Rules While the Scrum Master Is Away (5 min)

- **Stuck on a choice?** Use the recommendation in `decisions.md` or `entities-rationale.md`, write your choice as a comment on the ticket, and keep going. Do not wait for a meeting.
- **Blocked by someone else?** Comment on your ticket, mark it "blocked by" the other ticket, and say so at stand-up.
- **Bigger than estimated?** Comment with the new estimate as soon as you know.
- **Stand-ups:** twice a week, each person says did / do / blocks. Whoever is present writes the notes and uploads them to the board within 24 hours.
- **Card positions are the truth.** Move your own card. Fill in the completion report before Done.
- **Never push to `main`.** Branch from the ticket, open a pull request with `Closes #<ticket>`, get it reviewed, squash and merge.

**Decide:**

- [ ] Stand-up days and time for the next two weeks.

**Outcome:** fixed stand-up slots written in the notes.

---

### 9. Dates and Wrap-Up (10 min)

| Date | What |
|---|---|
| **Thu 27 Nov** | This session. Data model agreed. |
| **Fri 28 Nov** | D08 and D16 closed. Module and page lists posted for the container diagrams. CP's deadline to raise changes. |
| **Sat 29 Nov** | Drafts done: table explanations, contract sections, diagrams. |
| **Sun 30 Nov** | Walk-throughs and quality write-ups done. Contract v0.4 published. |
| **Mon 1 Dec** | All reviews done. |
| **Tue 2 Dec** | Fixes done. Report and slides put together. |
| **Wed 3 Dec** | Practice run. Sprint review notes and contribution declaration. |
| **Thu 4 Dec, noon** | Submit. (Deadline 18:00.) |

**Wrap-up, one sentence each:** what I own, my first ticket, and anything blocking me.

---

## Decisions to Record (copy into the G1 ticket)

- [ ] Data model confirmed by each owner
- [ ] Lockout length
- [ ] D08
- [ ] D16
- [ ] D14 (comments in search)
- [ ] Top-two tie-break
- [ ] Slice owners final
- [ ] Stand-up days and time
