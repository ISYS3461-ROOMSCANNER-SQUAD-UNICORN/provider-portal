# How We Work: Tickets, Branches and Pull Requests

**Team:** Provider Portal (PP)
**Board:** <https://github.com/orgs/ISYS3461-ROOMSCANNER-SQUAD-UNICORN/projects/1>
**Who this is for:** everyone on the PP team. Read it once, then use the cheat sheet at the end.

**Words used in this guide:**

| Word | Meaning |
|---|---|
| Ticket | A GitHub issue on the board. One piece of work. |
| Branch | Your own copy of the code to work on, so `main` stays safe. |
| Pull request (PR) | A request to put your branch into `main`. This is where review happens. |
| `main` | The shared code everyone builds on. Only reviewed work goes in. |
| Merge | Putting a pull request's changes into `main`. |

---

## 1. The Board Stages

| Stage | What it means | Who moves the card here |
|---|---|---|
| **Product Backlog** | Everything we know needs doing, most important at the top. | Scrum master |
| **Sprint Backlog** | Picked for this sprint. Must have an assignee, deadline, estimate and Definition of Done. | Scrum master |
| **In Progress** | Someone is working on it. | Assignee, when they start |
| **Review** | Pull request is open and a reviewer is assigned. | Assignee |
| **Staging** | Merged into `main`. Now checking it works with the rest of PP, and with CP if it talks to them. | Assignee, after merging |
| **Deployment** | Running in our Docker setup on the target machines (Milestone 2 only). | Assignee |
| **Done** | Every box ticked and completion report posted. Ready to demo. | Reviewer, after checking |
| **Documentation** | Records: stand-up notes, the API contract, design docs. | Whoever owns the record |

Rule of thumb: **the card always shows where the work really is.** If you stop working on it, move it back.

---

## 2. The Normal Flow, Step by Step

### Step 1: Pick up a ticket

- Take a ticket from **Sprint Backlog** that is assigned to you (or ask the scrum master for one).
- Read the Summary and Acceptance criteria. If anything is unclear, **comment on the ticket before starting** and tag the scrum master.
- Move the card to **In Progress**.

### Step 2: Make a branch linked to the ticket

Pick one way. Both link the branch to the ticket, so the board shows who started what.

**Terminal (fastest):**
```bash
gh issue develop 12 --checkout
```
This makes a branch called something like `12-add-room-search`, links it to ticket #12 and switches you to it.

**GitHub website:** open the ticket → right sidebar → **Development → Create a branch** → keep the suggested name. Then in your IDE terminal:
```bash
git fetch origin
```
```bash
git checkout 12-add-room-search
```

**Branch names always start with the ticket number.** That's how anyone can tell which ticket a branch belongs to.

### Step 3: Work and save often

- Commit small steps with plain messages: `add room search endpoint`, `fix date check in booking form`.
- Push at least once a day so your work is backed up and others can see progress:
```bash
git push -u origin 12-add-room-search
```
(After the first time, plain `git push` is enough.)
- Stuck for more than about an hour? Comment on the ticket and ask in the team chat. Don't wait for the stand-up.

### Step 4: Keep your branch up to date

If `main` has moved on while you worked, bring its changes into your branch before opening the pull request:
```bash
git fetch origin
```
```bash
git merge origin/main
```
If Git reports a **conflict** (you and someone else changed the same lines), fix the marked lines, then commit. If you're not sure which version is right, ask the person who wrote the other change.

### Step 5: Open a pull request

- On GitHub, open a pull request from your branch into `main`. The template asks for what changed, how you tested it, and the ticket number.
- Write **`Closes #12`** in it. When the pull request is merged, ticket #12 closes on its own.
- On the board: set **Assigned Reviewer** on the ticket and move the card to **Review**.

### Step 6: Review

**Reviewer:**
- Check the change against the ticket's Acceptance criteria. Run it if you can.
- Leave comments on specific lines. Be concrete: "this crashes if the date is empty" beats "check dates".
- When you're happy, click **Approve**.

**Owner (the person who wrote it):**
- Fix each comment, then reply to it: "Fixed in the last commit" or "Kept it because …". **Every comment gets a reply.** This is graded (TW-M02: each reviewed task shows how the owner handled the reviewer's feedback).
- Don't merge until the reviewer approves.

### Step 7: Merge

- After approval, the owner clicks **Squash and merge**. This turns all your commits into one tidy commit on `main`.
- Delete the branch when GitHub offers.
- Move the card to **Staging**.

### Step 8: Check it works with everything else

- Pull the latest `main`, run it, and check your feature still works alongside everyone else's.
- If it talks to CP, test it with CP's real system.
- Milestone 2: check it also runs in the Docker setup, then move the card to **Deployment**.

### Step 9: Finish

- Copy the **Completion report** box from the ticket into a **new comment** and fill it in.
- Tick the remaining Definition of Done boxes.
- The reviewer checks the report is there, then moves the card to **Done**.

---

## 3. When Things Go Wrong

### A bug in your own work, before it's merged

Just fix it on the same branch. No new ticket. Mention it in your completion report under "Problems I hit".

### A bug in work that's already merged

Someone else's feature, or your own from an earlier ticket.

1. **Make a new ticket** with the Task template:
   - Title: `[PP] Bug: booking total wrong when discount is cancelled`
   - Add the **bug** label.
   - In Summary, write three things: **steps to repeat it**, **what should happen**, **what actually happens**. Add a screenshot or error message if you have one.
   - Link it: "Found while working on #14. Probably comes from #8."
2. **Leave the original ticket closed.** Comment on it instead: "Bug found: #31". The original work was reviewed and accepted; the bug is new work and gets its own credit.
3. **Is it blocking you right now?**
   - **Small, and in the code you're already touching:** fix it in your branch, and write `Closes #31` in your pull request as well.
   - **Bigger, or in someone else's area:** tell the scrum master. They decide who fixes it and when. Carry on with other parts of your ticket meanwhile.
4. **Not blocking anyone?** It goes to Product Backlog and the scrum master prioritises it.

### `main` is broken after a merge

1. Whoever notices posts in the team chat straight away.
2. Quickest fix: open the merged pull request on GitHub and click **Revert**. That makes a new pull request that undoes it. Get it reviewed quickly and merged.
3. Make a bug ticket for the real fix, linked to the original.

### You're blocked by another ticket, or by CP

1. Comment on your ticket: what you're waiting for, and from whom. Example: "Blocked: need CP's rating endpoint (#5 in api-contract)".
2. Mark the link: ticket sidebar → **Relationships → Mark as blocked by** → pick the other ticket. (If the other thing isn't a ticket, the comment is enough.)
3. Say it at the next stand-up under **blocks**. This is graded, and if integration problems happen later, these records show whose side the delay was on.
4. Keep the card in **In Progress** if you can work on other parts. If you can't do anything else on it, move it back to **Sprint Backlog** and tell the scrum master, who will give you something else.

### The ticket is bigger than expected

- As soon as you know, comment with a new estimate: "Estimate was 6 hrs, now looks like 15 because …".
- The scrum master decides whether to split it (see section 5), cut scope, or move the deadline.
- Don't quietly work overtime to hide it. The estimate history helps us plan the next sprint.

### You find something extra that would be nice to have

Make a new ticket for it in Product Backlog. **Don't add it to your current branch.** Your pull request should do what the ticket says and nothing more, so it's easy to review.

### The requirement is unclear, or needs a team decision

- Comment on the ticket with the question and tag the scrum master.
- If it needs CP or the whole team, the scrum master makes a `decision` ticket (like the ones in [decisions.md](decisions.md)) and links it as blocking.

### You can't finish by the deadline

Say so **before** the deadline, at stand-up or in the ticket. The scrum master can re-plan if they know early. (Course rule TW-S07: if someone repeatedly doesn't deliver, they get a smaller task due in 48 hours, and after that it goes to the course coordinator. Telling us early keeps it from ever getting there.)

---

## 4. Linking Tickets Together

| You want to say | How | What you see |
|---|---|---|
| "This is related to #12" | Write `#12` anywhere in a ticket or comment | Both tickets show a link to each other |
| "Merging this pull request finishes #12" | `Closes #12` in the pull request description | #12 closes when the pull request merges into `main` |
| "This pull request finishes two tickets" | `Closes #12, closes #31` | Both close on merge |
| "This pull request is part of #12 but doesn't finish it" | `Part of #12` | Linked, but #12 stays open |
| "I can't continue until #20 is done" | Sidebar → **Relationships → Mark as blocked by** | "Blocked" shows on the ticket and the board |
| "This big ticket is made of smaller ones" | In the big ticket → **Create sub-issue** (or **Add existing issue**) | Parent shows a progress bar, e.g. 2 of 4 done |
| "This is the same as #12" | Comment `Duplicate of #12`, then close as **not planned** | GitHub marks it as a duplicate |

---

## 5. Big Features: Split Them

**Yes, a big feature gets several pull requests.** One giant pull request is hard to review, so the review gets rushed, bugs slip through, and it clashes with everyone else's changes.

**Rough size limit:** a pull request someone can review properly in about 30 minutes. That's usually under about 400 changed lines. If you're past that, split it.

### How to split

1. The scrum master (or you, with their OK) turns the big ticket into a **parent** and adds **sub-issues**, one per piece. Example for "Room booking":

   | Sub-issue | Piece |
   |---|---|
   | #40 | Database tables for price quote and booking |
   | #41 | Backend: create a price quote and hold the rooms |
   | #42 | Backend: receptionist approve / reject |
   | #43 | Frontend: receptionist booking list |
   | #44 | Connect to CP and test together |

2. **Each sub-issue goes through the normal flow:** its own assignee, branch, pull request (`Closes #41`), review and completion report. Different people can take different pieces, which also spreads the contribution credit.
3. **Order the pieces so `main` always works.** Usually: database → backend → frontend → connect to CP. Each piece should be usable or testable on its own, even if the whole feature isn't visible to users yet.
4. **The parent ticket closes last,** when all sub-issues are done. The scrum master closes it and posts a short summary comment.

### One person, one big ticket, several pull requests

If splitting into sub-issues feels like overkill (say, 2–3 pull requests by the same person):

- Earlier pull requests say `Part of #12`.
- The last one says `Closes #12`.
- Post one completion report at the end that lists all the pull requests.

---

## 6. Who Does What

| Role | Main jobs |
|---|---|
| **Scrum master** | Creates and prioritises tickets. Fills in board fields (assignee, deadline, estimate, priority). Splits big tickets. Decides on bugs and blockers. Runs stand-ups and uploads the notes within 24 hours. Keeps the board honest. |
| **Assignee (owner)** | Moves their own card. Makes the branch and pull request. Posts progress and blockers as comments. Replies to every review comment. Posts the completion report. |
| **Reviewer** | Reviews within 1 working day. Checks the acceptance criteria. Approves or asks for changes. Moves the card to Done once the completion report is posted. |
| **Everyone** | Comment instead of editing other people's tickets. Mention blockers at stand-up. Never push straight to `main`. |

---

## 7. Cheat Sheet

```text
Start      gh issue develop 12 --checkout            → card to In Progress
Save       git add -A && git commit -m "what I did" && git push
Update     git fetch origin && git merge origin/main
Finish     open a pull request with "Closes #12"     → set reviewer → card to Review
Review     reply to every comment, wait for Approve
Merge      Squash and merge, delete branch           → card to Staging
Check      runs with the rest of PP (+ CP, + Docker in M2)
Report     paste the Completion report as a comment → reviewer moves the card to Done
```

**Bug found?** Your own unmerged work: fix it on the branch. Already merged: new ticket, `bug` label, link both ways.
**Blocked?** Comment, mark "blocked by", say it at stand-up.
**Too big?** Comment with a new estimate; the scrum master splits it into sub-issues.
