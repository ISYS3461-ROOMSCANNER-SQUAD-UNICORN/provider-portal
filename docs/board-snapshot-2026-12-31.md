# Board snapshot: 31 Dec 2026

Where the Provider Portal stands, what we built and what is left. Taken from the board, the open PRs and `main` on 31 Dec 2026, about 01:00, and compared with the requirements ([Provider Portal](ProviderPortalSRS_v1.0.pdf), [common](CommonRequirements_v1.0.pdf)) and the [Milestone 2 plan](team-agenda-m2.md). The board is the live version; this file is not updated.

**Milestone 2 is due Wed 13 Jan 2027, 18:00.** We are in Sprint 3 (28 Dec – 3 Jan).

## In short

- Search, booking, ratings, notices to CP and the payment check are merged and deployed from `main`.
- Login, cancelling and refunds are built and waiting for review.
- Rooms are mostly built. PayPal keys, discounts, room photos, the hotel profile and the $200 PMS plan are not started.
- We can't run the joint test with CP yet: the login rules and keys between the two systems are not finished.
- We aim for the Medium level in every feature. Ratings is the only feature with everything built and merged ([details](#requirements)).
- The plan was to have every feature built by 27 Dec. The Sprint 2 cards that are still open are past their due dates (22–27 Dec).

## The board

161 cards, including the 18 made on 31 Dec for the final steps (#225–#242, all in Sprint Backlog, Iteration 4):

| Column | Cards |
|---|---|
| Product Backlog | 11 (9 are stretch goals) |
| Sprint Backlog | 37 |
| In Progress | 5 |
| Review | 7 |
| Staging | 20 |
| Done | 75 |
| Documentation | 6 |

## What we did

**Merged**

| Area | What works | Cards |
|---|---|---|
| Hotel side | Add and edit branches, city list | #138 |
| Search for CP | Search, one hotel's rooms, free rooms count bookings, one-minute saved results | #140, #177, #182, #210 |
| Ratings | Rating numbers from CP | #180 |
| Booking | US and Canada databases, price quote with a 15-minute hold, book, approve or decline, lists and archive | #141, #183–#188 |
| Payment | Check with PayPal that the customer paid | #159 |
| Notices to CP | Sent and retried until CP receives them | #144 |
| Servers | Live site, two backend copies, deploys on each merge to `main` | #155, #162 |
| Testing | Fake CP, PayPal sandbox accounts | #142, #145 |

**Built, waiting for review**

| PR | What it does | Cards | Waiting for |
|---|---|---|---|
| #215 | Cancel a booking and save the refund | #160 | Dong's second review |
| #223 | Send refunds through PayPal | #161 | A reviewer, and #215 merged first |
| #221 | Warn us when CP refuses a booking notice | #217 | Dong's second review |
| #224 | Register, activate and log in | #136, #137 | Huy's review |
| api-contract #12 | Contract v1.0 | #164 | CP |

All checks pass on the four Provider Portal PRs. #224 is built on Huy's #204 and includes all of its commits, so #204 can be closed once #224 is merged.

## Requirements

Medium target, checked against the code in `main` and the open PRs. "Merged" means the code is in `main`. It doesn't mean it was tested with the real CP: that hasn't happened yet for any feature.

| Feature | State | Still missing |
|---|---|---|
| 2.1 Register | In review (#224) | |
| 2.2 Log in | In review (#224) | Log out, and refusing a cancelled login (#167) |
| 2.3 Profile | Not started | Edit profile, hotel type, logo (#169) |
| 2.4 Branches | Merged | |
| 2.4 Rooms and amenities | Half-way (#139) | See the half-way table |
| 2.4 Delete a room | Half-way (#175) | Moving the room to the archive |
| 2.4 Room images | Not started | Upload (#172). CP's room pages can already show them |
| 2.4 Booking lists and archive | Merged | One box to check on #187 |
| 2.5 Search | Merged, with gaps | Search words (#139), hotel type and logo (#169), hotel name (#220), images (#172) |
| 2.6 Book, approve, decline | Merged | |
| 2.6 Payment check | Merged | A screen where hotels enter their PayPal keys (#168) |
| 2.6 Cancel and refund | In review (#215, #223) | Screens (#176) |
| 2.7 Ratings | Merged | |
| 2.8 Discounts | Not started | Packages (#173), pick one for a room (#174) |
| 2.9 PMS plan, $200 a year | Not started | Sign-up, payment, status on the profile (#170) |
| 2.10 Event top two | Not started | Live link with CP (#181) |
| Only CP can call us, real calls both ways | Half-way | Keys (#166), checks and token rules (#165, #216), joint test (#163) |
| Booking data split by country, Redis cache | Merged | Clear the cache when rooms change (#211) |
| Runs in Docker on our server | Done | CP has to run on its own machine |

**Final steps**

| Card | Owner | Due |
|---|---|---|
| #241 Sprint 3 review and retro | Everyone | Sun 3 Jan |
| #225 Shared buttons and labels | Lam | Mon 4 Jan |
| #226 Run the joint test with CP | Duc Anh | Tue 5 Jan, CP to agree |
| #232 Demo data | Dong | Tue 5 Jan |
| #227–#231 My part works with CP | One each | Wed 6 Jan |
| #233 Bug fixing day | Everyone | Thu 7 Jan |
| #234 Final check of the live site | Duc Anh, Lam | Fri 8 Jan |
| #235 Lecturer review notes | Dong | Within 24 hours of the session |
| #236 Update the design diagrams | Duc Anh | Fri 8 Jan |
| #237 Practice run | Everyone | Sat 9 Jan |
| #242 Sprint 4 review and retro | Everyone | Tue 12 Jan |
| #238 Contribution declaration | Duc Anh | Wed 13 Jan, 15:00 |
| #239 Zip and submit | Duc Anh | Wed 13 Jan, 18:00 |
| #240 Peer reviews | Everyone | Fri 15 Jan, 18:00 |

**Extra goals above Medium**

- Taken and built: two backend copies (#35, #162).
- Taken, still open: teamwork at the top level (#33), JSON examples (#34), refresh tokens (#37), Google sign-in (#38). The rule is to start new features only after the Medium work is done.

## Dates

| Date | What |
|---|---|
| Fri 1 Jan, 18:00 | API contract, by the "Friday two weeks before" rule. v0.5 is in the contract repo; v1.0 is waiting for CP. The plan says to confirm this date with the lecturer |
| Sun 3 Jan | Sprint 3 ends |
| Tue 5 – Wed 6 Jan | Joint test, then every part works with CP. The plan said 3 Jan, but the keys and token rules aren't built yet |
| Mon 4 – Tue 12 Jan | Lecturer review, demo data, bug fixing, practice run (Sat 9 Jan) |
| Wed 13 Jan, 15:00 | Contribution declaration |
| **Wed 13 Jan, 18:00** | **Milestone 2** |
| Fri 15 Jan, 18:00 | Peer reviews |

## What is left

### Half-way

| Card | Owner | State |
|---|---|---|
| #139 Rooms and amenities | An | Room list, form and saving are written. Left: search words, stopping the room count going below what's booked, telling search about changes, tests, small screen fixes |
| #175 Delete a room into the archive | An | Dialog and button are on the #139 branch. Nothing behind them yet |
| #179 Search: load more results | Lam | Already works in `main`: 20 results per page and a token for the next page. Lam's extra test isn't pushed yet. Lam asked on the card to change the third box, because CP shows the results, not us. Waiting for Duc Anh's answer |
| #181 Event top two | Lam | No code on GitHub yet. The sprint plan lists it as one we never drop |
| #178 Deploy on merge | Duc Anh, Lam | Deploys already work. The card's three boxes still need checking |

### Not started, in suggested order

| # | Card | Owner | Why here |
|---|---|---|---|
| 1 | #168 Save and check PayPal keys | Huy | Each hotel needs its own keys to be paid |
| 2 | #166 Swap keys with CP | Huy | Nothing between PP and CP works without it |
| 3 | #165 and #216 Only CP gets in, with the agreed token rules | Huy | CP's calls and our notices are refused until this is done |
| 4 | #169 Profile and logo | Huy | CP's hotel type filter finds nothing until a hotel can choose its type |
| 5 | #218 Make booking follow contract v1.0 | Dong | Needed for the joint test |
| 6 | #176 Cancel and refund screens | An | Needs #215 |
| 7 | #173 Discount packages | An | |
| 8 | #174 Pick a discount for a room | An | Needs #139 and #173 |
| 9 | #167 Log out | Huy | Needs #224 |
| 10 | #211 Clear saved search results when rooms change | Lam | Best done together with #139 |
| 11 | #220 Hotel's name in search results | Lam | |
| 12 | #172 Room images | An | |
| 13 | #170 PMS $200 plan | Huy | Needs #168. First to drop if we fall behind |
| 14 | #171 One error format | An | Partly built: wrong input and "not found" already use it |

### Other open cards

- **#158 Lock the fields CP uses, and #163 Joint test script** (Duc Anh): waiting for CP's answers and a test date. The first date, 29 Dec, has passed.
- **#214 Real activation emails** (Lam): the server can send email. One box left: register on the live site after #224 is merged.
- **#189 Sprint 2 review and retro** (everyone): not done.
- **#219 Tidy up the booking page** (Dong) and **#133 Setup follow-ups**: not planned into a sprint yet.
- **#132 Learning time** (An): still in progress.

### Closing the Staging cards

None of the 20 Staging cards has a completion report yet. Each owner posts theirs, then the card moves to Done.

| Owner | Cards |
|---|---|
| Huy | #130 |
| An | #138 |
| Lam | #129, #140, #177, #180, #182, #210 |
| Dong | #141, #142, #183, #184, #185, #186, #187, #188, #209 |
| Duc Anh | #159 |
| Duc Anh and Lam | #155, #162 |

Some boxes on these cards are also unticked and need checking: #129, #159, #182, #184, #187, #188, #210.

### Board records to fix

The rules count a Done card as invalid if it skipped a step or has unticked boxes. Fewer than 10% may be invalid.

- **Unticked boxes on Done cards:** #124, #128, #131 and #190.
- **No reviewer or estimate:** #209, #210, #211, #214, #216, #217, #218 and #220. #155 has no estimate.
- **The Deployment column is empty.** Development cards should pass through it on the way from Staging to Done.
- **Meeting minutes:** two a week are required. Weeks 8 and 9 have only one linked, and there is no card for this week yet. Weeks 6 and 7 have both, but the second box isn't ticked.

## Waiting on CP

- Review contract v1.0 (api-contract #12), including the scope names.
- Send us their public key, and take ours.
- Agree a date for the joint test.

## Next steps

1. Review and merge #215, then #223. Review and merge #221 and #224.
2. Finish #139, then #175.
3. Do the PayPal keys and the CP keys and token rules (#168, #166, #165, #216).
4. Start the event link (#181) and the profile (#169), because CP needs both.
5. Run the joint test with CP.
6. Finish the remaining features: discounts, room images, screens, log out.
7. Do the final steps from 4 to 12 Jan (#225–#242).
