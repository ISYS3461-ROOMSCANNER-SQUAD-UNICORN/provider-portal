# Provider Portal: Stretch Goals Beyond Medium

**Team:** Provider Portal (PP)
**Base target:** Medium across the board
**Prepared:** 22 Nov 2026
**Status:** ✅ Decided 26 Nov 2026: we take **every stretch goal except S05 (headless UI)**. Still start each one only after its Medium work is done.

**🔄 Update (4 Dec 2026, design review):** S08 (PayPal webhook) and S09 (live receptionist updates) are **dropped**. We take S02, S03, S04, S06 and S07. The design report (section 8) shows what each one changes.

This doc lists small step-ups above Medium (Ultimo items, plus a few ungraded extras) that we might add once Medium is safe. For the core decisions, see [decisions.md](decisions.md). For data and system design, see [entities-architecture.md](entities-architecture.md).

Each item has four parts:

- **What we're deciding:** the question in plain words.
- **Requirement source:** the requirement ID, document and page, with a close paraphrase. Check the PDF for exact wording.
- **Options:** each one's good and bad points.
- **Recommendation:** our suggested choice, with a rough effort estimate.

---

## Rules for Picking a Step-Up

A step-up is only worth doing if it passes all three tests:

1. **Small:** days of work, not weeks.
2. **Independent:** doesn't need CP or another squad, so nobody can block us.
3. **Additive:** adds to Medium rather than *replacing* a Medium feature.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§1 Purpose** (Common Req p.2): Keep lower-level behaviour when refining a feature. Where a higher level replaces an implementation, demonstrate the replacement rather than both versions.

That last point is why test 3 matters. A half-finished *replacement* (e.g. escrow instead of direct payment) can cost us the Medium marks it replaces.

**Never start a step-up until all Medium work for that area is done and demoed in Staging.**

---

## A. Check First

### S01. How partial Ultimo is marked

**What we're deciding:** Does a single Ultimo requirement earn marks on its own, or only a whole feature group at Ultimo? This decides whether the smaller items below (S06, S07) are worth anything.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§1 Purpose** (Common Req p.2): Simplex, Medium and Ultimo identify feature-specific achievement requirements.
> - **§2 intro** (Common Req p.2): Backend and frontend architecture levels are selected independently.

| Option | Good | Bad |
|---|---|---|
| **Ask the lecturer (or check the marking rubric) this week** | No wasted effort. One message. | Must wait for the answer. |
| Assume single items count | Lets us start now. | Might spend days on work worth nothing. |
| Assume only whole groups count | Safe. | Might skip easy marks. |

**Recommendation:** Ask now, alongside the PMS question (D31). Until we hear back, only do S02 to S05, which are worth it either way.

**Effort:** 10 minutes

**Decide with:** Lecturer

---

## B. Nearly Free

### S02. Teamwork at Ultimo level

**What we're deciding:** The teamwork section has an Ultimo level that is mostly about discipline, not code:

- a checklist Definition of Done on every task;
- fewer than 10% of Done tasks invalid;
- a frequently updated board;
- reviewers assigned;
- on-time records.

Do we commit to it?

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **TW-U01** (Common Req p.8): Every task has a checkbox Definition of Done covering all completion conditions (testing, review; deployment in Milestone 2). Complete it before Done.
> - **TW-U02** (Common Req p.8): A Done task that skipped workflow or has an incomplete Definition of Done is invalid. Invalid tasks must stay under 10% of all Done tasks.
> - **TW-U03 / TW-U05 / TW-U06** (Common Req p.8): Use the board frequently and accurately. Hold sprint retrospectives. Upload stand-ups on time. Assign reviewers with owners. Meet all contribution and peer-review duties.
> - **§4.5** (Common Req p.8–9): The same 10% test applies to missing assignee, deadline and estimate on tasks moved from In Progress to Done.

| Option | Good | Bad |
|---|---|---|
| **Commit to Ultimo teamwork** | Mostly habits we need anyway. The issue template already has a Definition of Done checklist. The board already has the right stages and fields. | Needs everyone to keep tickets tidy. One careless member can push us over 10%. |
| Stay at Medium teamwork | Less pressure. | Gives up the cheapest Ultimo marks in the whole project. |

**Recommendation:** Commit, with three habits:

1. Create tickets only through the **Task** issue form, never as blank drafts.
2. Before moving a ticket to Done, the owner ticks every Definition of Done item.
3. In each stand-up, one person spends 5 minutes checking Done tickets for missing fields.

**Effort:** About 10 minutes a week per person

**Decide with:** PP only

---

### S03. JSON examples for every endpoint

**What we're deciding:** Ultimo asks for an example JSON object for every API endpoint, on top of Medium's typed fields.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **TW-U04** (Common Req p.8): Document JSON request and response structures, field types and example JSON objects for every API endpoint.
> - **TW-M01** (Common Req p.8): Medium requires typed JSON request/response structures.

| Option | Good | Bad |
|---|---|---|
| **Add examples to every endpoint in contract v0.3** | Most endpoints already have examples. The examples double as test data for our fake CP (A19). | Must keep the examples correct as fields change. |
| Typed fields only (Medium) | Less to maintain. | Gives up an almost free Ultimo item. |

**Recommendation:** Add examples to every endpoint while writing v0.3 (D30). That includes request *and* response, plus one error example.

**Effort:** Half a day, shared with CP

**Decide with:** CP

---

## C. Small, Plan Early

### S04. Backup booking backend

**What we're deciding:** Ultimo asks for a spare copy of the booking service. If the main one fails, requests from both our website and CP automatically go to the spare. Because our whole backend is one app, "a spare booking service" means a second copy of the backend.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-BOOK-U01** (PP SRS p.10): At least one redundant instance of the PP booking service. If the primary fails, booking requests from both the PP frontend and the CP subsystem are automatically forwarded to an available instance through their normal entry points. The instance keeps serving with the required data and compatible requests.
> - **§2.6.3 evidence** (PP SRS p.10): Stop the primary booking service and show successful requests from both the PP frontend and CP through the redundant instance.

| Option | Good | Bad |
|---|---|---|
| **Two copies of the backend behind our front-door server (D22), which switches to the spare when the first stops answering** | Reuses the front-door server we're already setting up for HTTPS. Logins work on both copies, because login tokens live in Redis, not in the app. Both copies share the same databases, so no data copying. Easy to demo: stop one container, keep booking. | Both copies would run the background jobs (payout checks, notice retries) twice, so add a "run once" lock (e.g. ShedLock on the database). Uses more memory on the PP machine. |
| A separate small booking-only app as the spare | Closer to the wording "booking service". | Breaks our single-app design. Two codebases to keep in step. |
| Skip | No effort. | Misses a demo-friendly Ultimo item. |

**Recommendation:** Two backend copies behind the front-door server. Keep everything stateless (no logins or uploads stored inside the app), which we planned anyway. Add the "run once" lock to the background jobs.

**🔄 Update (29 Nov 2026): on Render.** The backend runs as one Render service with two instances. Render's router spreads requests and skips an instance that fails its health check, so there is no front-door server of our own (D22). Two things to settle: (1) **the demo:** Render does not let us stop one chosen instance, so we need a way to show "the main copy is down", for example a hidden admin switch that makes one instance fail its health check; (2) **uploaded images:** the two instances cannot share a disk on Render, so images go to Cloudflare R2 (A09).

**🔄 Update (4 Dec 2026):** what S04 needs, all in the design:

- **Two identical backend instances** on one Render service. Nothing is kept inside the app: logins in Redis and PostgreSQL, images in R2.
- **ShedLock** so each payout job (payout sender, status check) runs on one instance at a time. If that instance dies, its lock runs out and the other takes over. The notice sender needs no ShedLock: both instances run it, and the instance that takes a notice holds its row for 5 minutes (#144, 21 Dec).
- **Event requests answered on the connection they came in on** (D23), so either instance can hold CP's STOMP connection.
- **Demo:** take one instance down and show bookings from our website and from CP still go through.

**Effort:** 2–3 days

**Decide with:** PP only (CP keeps calling the same address)

---

### S05. Headless UI components

**What we're deciding:** Ultimo frontend asks us to split behaviour from appearance for at least two common UI pieces and two business components, so the same behaviour can look different on different pages.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **FE-U01** (Common Req p.12): Apply headless components to at least two common UI elements and two business components that share templates or actions; allow their look to be customised per page.
> - **FE-U02** (Common Req p.12): Separate reusable behaviour from page-specific rendering while keeping UI, hook and service boundaries, with global state in its own layer.
> - **ARCH-D03** (Common Req p.4): The frontend component diagrams change to "a business component and its headless component" if we choose this level.

| Option | Good | Bad |
|---|---|---|
| **Design 4 headless pieces from the start** (e.g. a data table and a dialog as common pieces; a booking list and a room form as business pieces) | Cheap if planned before building. These pieces repeat across pages anyway (booking lists in several tabs, room form for create and edit). | Slightly more thinking up front. The team must learn the pattern (behaviour in a hook, look passed in from the page). |
| Retrofit later | No up-front cost. | Expensive: every page using those pieces must be rewritten. |
| Skip (stay Medium frontend) | Simplest. | Misses a moderate Ultimo item. |

**Recommendation:** Decide **before** the frontend build starts. If yes, build the 4 pieces headless from day one, and draw the M1 frontend component diagrams at the Ultimo level (ARCH-D03).

This is the one step-up where *timing* matters more than effort.

**Effort:** 2–3 days extra if planned early; much more if retrofitted

**Decide with:** PP only

---

### S06. Refresh tokens for login

**What we're deciding:** Ultimo login uses a short-lived access pass plus a longer-lived refresh pass, so users stay signed in without retyping their password.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-LOGIN-U02** (PP SRS p.5): For both local and SSO sessions, use short-lived access tokens and longer-lived refresh tokens. Access tokens carrying identity must use JWE.

| Option | Good | Bad |
|---|---|---|
| **Add refresh tokens for local accounts** | Redis is already set up for login. Small change to login and logout. Nicer for the receptionist. | Only half the requirement unless we also do Google sign-in (S07). |
| Skip | No effort. | None, if partial Ultimo isn't marked. |

**Recommendation:** Only if S01 says single Ultimo items count.

**🔄 Update (4 Dec 2026): taken; design settled.**

- **Lengths:** 15-minute access pass, 7-day refresh pass.
- **Stored in PostgreSQL** (`refresh_token` table, hash only), so sessions survive a Redis restart.
- **Each refresh pass works once.** If a used one comes back, every session of that account is signed out, because reuse means it was copied.
- **One tab refreshes at a time.** Open tabs share one refresh pass, so the website lets one tab refresh (the browser's Web Locks API) and the others pick up the new pass. A normal second tab never trips the reuse rule.
- **In the browser:** access pass in memory only; refresh pass in an `httpOnly` cookie.

**Effort:** 1–2 days

**Decide with:** PP only

---

## D. Medium Effort, Only If Ahead

### S07. Google sign-in

**What we're deciding:** Ultimo registration and login let providers sign up and log in with one external account (Google, Microsoft or Facebook).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-REG-U01** (PP SRS p.3): Register with one chosen SSO provider and use the same one for login.
> - **PP-REG-U02** (PP SRS p.3): Ask for missing required fields, block password login for SSO accounts, no email validation needed.
> - **PP-LOGIN-U01** (PP SRS p.5): After SSO login, issue our own JWE with the provider's identity plus our user ID and role.
> - **PP-REG-U03, PP-LOGIN-U03/U04** (PP SRS p.4–5): The rest of these groups needs accounts split across databases. Not planned.

| Option | Good | Bad |
|---|---|---|
| **Google only, via Spring Security's built-in sign-in support** | Most people have Google accounts. Spring does most of the work. Looks good in a demo. | Extra flows: "complete your profile" screen, blocking password login for SSO accounts. Needs a Google developer project. The rest of the Ultimo login group still can't be completed. |
| Skip | No effort. | Misses a visible feature. |

**Recommendation:** Only if Medium is finished early **and** S01 says partial items count.

**Effort:** 3–4 days

**Decide with:** PP only

---

## E. Ungraded Extras

### S08. PayPal webhook for payout status

**Status:** ❌ Dropped (4 Dec 2026). On 22 Nov we moved it into D05 as core work. The design review dropped it: each provider sends payouts from its own PayPal app, so a webhook would have to be registered in every provider's app. The payout job checks PayPal for the status instead (D05), which meets PP-MONEY-M03. Kept below for the record.

**What we're deciding:** Use PayPal's webhook (instant notice) on top of checking PayPal ourselves (D05).

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-MONEY-M03** (PP SRS p.9): Report actual payout status and failure cause. The SRS doesn't say *how* we find out.
> - **DEP-M01** (Common Req p.13): Machines are networked together. Our demo network isn't reachable from the internet.

| Option | Good | Bad |
|---|---|---|
| **Skip: check right after sending, then every 30 seconds** | Already meets the requirement. Works on any network. | Up to 30 seconds' delay (usually seconds in practice). |
| Add webhook through a tunnel (Cloudflare Tunnel or ngrok) | Instant. | Tunnel must be running and the internet up during the demo. The address may change on restart. We must check PayPal's signature on every notice. No extra marks. |

**Recommendation:** Skip.

**Effort:** 1–2 days if done

**Decide with:** PP only

---

### S09. Live updates on the receptionist's screen

**What we're deciding:** When a new booking arrives, show it on the receptionist's screen immediately, without a refresh.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **PP-ROOM-M02** (PP SRS p.7): Show booking records in workflow lists with newest pending first. No real-time requirement.

| Option | Good | Bad |
|---|---|---|
| **Skip; refresh the list every 30 seconds** | No extra work. | Small delay. |
| Push over the live connection we already run for CP (STOMP, A11) | Impressive in a demo, especially next to CP's live notifications. Reuses existing setup. | More frontend work. Must make sure each provider only gets its own bookings. No marks. |

**Recommendation:** Skip unless there's spare time in the final week. It's the most demo-friendly extra on this list.

**❌ Dropped (4 Dec 2026).** Not a Medium requirement. With two backend instances (S04), the new booking may land on one instance while the receptionist's connection is held by the other, so pushing it needs extra work for no marks. The list loads fresh each time the receptionist opens it.

**Effort:** 1–2 days

**Decide with:** PP only

---

## F. Deliberately Skipped

### S10. Ultimo items we won't do

**What we're deciding:** Confirm, as a team, the Ultimo items we're **not** doing, so nobody starts them by accident.

> **Requirement source** (close paraphrase; check exact wording at the page given):
> - **§1 Purpose** (Common Req p.2): Higher levels can *replace* lower ones; demonstrate the replacement, not both.

| Ultimo item | Why we skip it |
|---|---|
| Anything over Kafka: search (PP-SEARCH-U02), ratings (PP-RATING-U01/U02), events (PP-EVENT-U01/U02), bookings (PP-ROOM-U02), all of INT-U01–U03 | Needs CP to switch too, and replaces our Medium REST/socket work |
| Microservices, API gateway, service discovery (BE-U01–U09) | Replaces our Medium modular monolith |
| Five machines per team (DEP-U01–U06) | Replaces our Medium deployment; needs lots of hardware |
| Accounts split across databases (PP-REG-U03, PP-LOGIN-U03/U04, PP-PROFILE-U01/U02) | Large and fiddly, little demo value |
| Shard-only search (PP-SEARCH-U01) | Rooms aren't sharded in our design |
| Escrow payment (PP-MONEY-U01) | Joint with CP, and *replaces* the Medium payment flow. High risk. |
| Circuit breaker on login (PP-LOGIN-U06) | Meaningless inside one app: there's no separate login service to protect |
| Cross-squad PMS sharing (PP-PMS-S02) | Depends on another squad |

**Recommendation:** Agree on this list and revisit only if S01's answer changes things.

**Decide with:** PP only (tell CP so they know what we're not building)

---

## Summary

| # | Step-up | Effort | Recommendation | Priority |
|---|---|---|---|---|
| S01 | Ask how partial Ultimo is marked | 10 min | Ask this week | High |
| S02 | Teamwork at Ultimo | ~10 min/week each | Commit | High |
| S03 | JSON examples for every endpoint | ½ day | Do in contract v0.3 | Medium |
| S04 | Backup booking backend | 2–3 days | Taken; two Render instances + ShedLock | Medium |
| S05 | Headless UI components | 2–3 days if early | ❌ Not taken (26 Nov) | — |
| S06 | Refresh tokens | 1–2 days | Taken; one-tab refresh (4 Dec) | Low |
| S07 | Google sign-in | 3–4 days | Taken | Low |
| S08 | PayPal webhook | — | ❌ Dropped 4 Dec; payout job checks status (D05) | — |
| S09 | Live receptionist updates | 1–2 days | ❌ Dropped 4 Dec | — |
| S10 | Skip list | n/a | Agree as a team | Low |

## Open Questions

- Lecturer's answer on partial Ultimo marks (S01).
- Which Render plan does the backend need for two always-on instances (S04)?
- Does CP plan any Ultimo items that affect us? For example, if CP wanted Kafka for ratings, we'd have to join in.
