# Shared: actions and flows

The app shell and the standard states used by every slice. Navigation, the 404 page and "try again" have no SRS ID of their own; they are the frontend baseline every slice relies on.

| # | Receptionist action | Requirement | Page (mock file) | URL path |
|---|---|---|---|---|
| A1 | Move between sections with the menu | None (app shell) | `layout.html` | `/bookings`, `/properties`, `/discounts`, `/ratings`, `/profile`, `/subscription` |
| A2 | Log out (same as S1 A7) | PP-LOGIN-M03, M04 | `layout.html` (sidebar foot) → `../S1-Accounts/login.html` | `/login` |
| A3 | Open an unknown URL | None (app shell) | `not-found.html` | anything not in the route list |
| A4 | Get sent to login when the session ends | PP-LOGIN-M03, PP-LOGIN-U02 | `states.html?state=session` → `../S1-Accounts/login.html` | `/login` |
| A5 | Try again after an error | None (standard state) | `states.html?state=error` (each slice has its own error state) | same page |

## A1. Move between sections with the menu
**Start:** any signed-in page, e.g. Bookings.
1. Look at the sidebar → the current section has a pink bar and white text. Bookings shows a pink count of bookings waiting.
2. Click **Properties** → the branch list opens, Properties is now highlighted, crumbs say "Properties".
3. Open a branch's rooms → crumbs say "Properties › New York Midtown" (full branch name); click **Properties** in the crumbs to go back up.
4. On a narrow screen (under 900px) the menu is a row across the top; swipe it sideways to reach Profile and Subscription.
**End:** the chosen section, with the shell unchanged.
**If it goes wrong:** the section can't load its data → that page's error state (A5).

## A2. Log out
**Start:** any signed-in page.
1. Click the **log out** icon at the bottom of the sidebar (screen readers hear "Log out"). On narrow screens use **Log out** in the Session card on `../S1-Accounts/profile.html`.
2. PP ends the session on the server so the token can't be used again (PP-LOGIN-M03).
**End:** Log in page, empty form.
**If it goes wrong:** the server can't be reached → the browser still forgets the token and opens Log in; the server-side token expires on its own.

## A3. Open an unknown URL
**Start:** the receptionist types or follows a link that isn't a real page, e.g. `/bookingz`.
1. The shell and menu still show, no menu item is highlighted.
2. The content says **We can't find that page** and "The link may be old or typed wrong."
3. Click **Back to bookings** → Bookings opens.
**End:** Bookings, or any section picked from the menu.
**If it goes wrong:** nothing else; this page is the fallback.

## A4. Get sent to login when the session ends
**Start:** any signed-in page; the token expired or was revoked (e.g. logged out in another tab).
1. The next action that talks to the server is rejected.
2. A dialog says **Your session ended** and "Log in again to keep working." (`states.html?state=session`, click **Show as dialog**).
3. Click **Log in again** → Log in page.
4. Log in → back on the page they were on.
**End:** same page as before, signed in again.
**If it goes wrong:** wrong password on login → login's own error state.

## A5. Try again after an error
**Start:** a page whose data didn't load, e.g. Bookings.
1. A red alert says what happened and what to do: "Couldn't load bookings. Check your connection and try again."
2. Click **Try again** → the loading skeleton shows (`states.html?state=loading`).
3. Data loads → the normal page. Still failing → the same alert.
**End:** the page with its data, or the alert again.
**If it goes wrong:** the browser is offline → a yellow "You're offline" alert shows instead and the page reloads when the connection is back (`states.html?state=session`).
