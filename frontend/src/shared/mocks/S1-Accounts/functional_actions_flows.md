# S1 Accounts: actions and flows

| # | Receptionist action | Requirement | Page (mock file) | URL path |
|---|---|---|---|---|
| A1 | Register an account | PP-REG-S01, S02, S04, M01, M02, M03 | `register.html` | `/register` |
| A2 | Activate the account from the email | PP-REG-S03 | `activate.html` | `/activate?token=…` |
| A3 | Get a new activation link | PP-REG-S03 | `activate.html`, `login.html` | `/activate?token=…`, `/login` |
| A4 | Log in with email or phone | PP-LOGIN-S01, S02, M01, PP-REG-S03 | `login.html` | `/login` |
| A5 | Log in with Google and finish details | PP-REG-U01, U02, PP-LOGIN-U01 (team stretch S07) | `login.html`, `register.html`, `google-details.html` | `/login`, `/register`, `/login/google/details` |
| A6 | Get locked out after too many tries | PP-LOGIN-M02 | `login.html` | `/login` |
| A7 | Log out | PP-LOGIN-M03, M04 | sidebar on any in-app page, or `profile.html` | any page → `/login` |
| A8 | View and edit the profile | PP-PROFILE-S01 | `profile.html` | `/profile` |
| A9 | Upload a logo | PP-PROFILE-M01 | `profile.html` | `/profile` |
| A10 | Add or replace PayPal keys | PP-MONEY-M01, M02 | `profile.html` | `/profile` |
| A11 | View the subscription | PP-PMS-S01 | `profile.html`, `subscription.html` | `/profile`, `/subscription` |
| A12 | Pay the $200 subscription | PP-PMS-S01 | `subscription.html` | `/subscription` |
| A13 | Come back from PayPal | PP-PMS-S01 | `payment-return.html` | `/subscription/return?result=success\|cancelled` |

## A1. Register an account
**Start:** Register page (`register.html`), from "Create an account" on the log in page.
1. Type email, then pick the calling code (for example US +1) and type the phone number.
2. Pick the country of residence from the list. It can differ from the phone code and the hotel's country.
3. Type company name and address.
4. Type a password (8+ characters, 1 uppercase, 1 number, 1 special character) and type it again.
5. Click **Create account** → the card changes to "Check your email" with the address used.
**End:** "Check your email" (state Sent). The link in the email works for 24 hours.
**If it goes wrong:** Bad values show red fields with a message under each, for example "Phone number is too long" or "Passwords don't match" (state Validation error). An email that already has an account shows "This email already has an account. Log in or use another email." (state Duplicate email). Every field is required.

## A2. Activate the account from the email
**Start:** The activation email. Mock: "Open the link from the email" on the Sent state of `register.html`.
1. Click the link in the email → "Activating your account…" (state Activating).
2. Wait a second → "Your account is active" (state Done).
3. Click **Log in** → log in page.
**End:** Log in page; the password now works.
**If it goes wrong:** A link older than 24 hours shows "This link has expired" (state Link expired). See A3.

## A3. Get a new activation link
**Start:** Expired link page (`activate.html?state=expired`), or the log in page when the account is not active yet (`login.html?state=inactive`).
1. Click **Send a new link** (or **Resend activation link** on log in) → "We sent a new link" (state Link sent).
2. Open the new email and click the link → A2 step 1.
**End:** "We sent a new link". Older links stop working.
**If it goes wrong:** Resend from the Sent state on `register.html` also works ("Resend link").

## A4. Log in with email or phone
**Start:** Log in page (`login.html`).
1. Type the email, or the phone with country code (for example +1 212 555 0148).
2. Type the password.
3. Click **Log in** → button shows "Logging in…" (state Loading).
**End:** Bookings page (`../S4-Booking/bookings.html`, `/bookings?status=waiting`).
**If it goes wrong:** Wrong details show "Email, phone or password is wrong. Check them and try again." under the password (state Wrong password); the message does not say which one is wrong. An account that is not activated shows "Activate your account first." with a resend button (state Not activated).

## A5. Log in with Google and finish details
**Start:** Log in page (**Continue with Google**) or Register page (**Sign up with Google**).
1. Click the Google button → Google's sign-in page (outside the portal).
2. Pick the Google account → back in the portal.
3. Returning Google user: lands straight on Bookings. New Google user: "Finish signing up" page (`google-details.html`) with the Google email shown read-only.
4. Fill in phone (with calling code), country of residence, company name and address. There is no password.
5. Click **Create account** → Bookings page.
**End:** Bookings page. The account is active right away, no activation email.
**If it goes wrong:** Missing or bad fields show messages under them (state Validation error). If the Google email already belongs to a password account: "This email is registered with a password. Log in with your password." with a **Log in with password** button (state Email has password). Accounts are not linked automatically.

## A6. Get locked out after too many tries
**Start:** Log in page.
1. Type a wrong password 5 times within 60 seconds. Tries with the email and with the phone count together.
2. On the 5th failure → "Too many attempts. Try again in 15 minutes." and the **Log in** button is disabled (state Locked).
**End:** Log in page, locked. After 15 minutes the account unlocks by itself and A4 works again.
**If it goes wrong:** Nothing to do but wait; there is no unlock button.

## A7. Log out
**Start:** Any in-app page (sidebar).
1. Click the log out icon next to "Harbor Mist Hotel" at the bottom of the sidebar → log in page. On narrow screens (no sidebar footer), click **Log out** in the Session card on Profile (`profile.html`).
Same action as Shared A2.
**End:** Log in page. The old session no longer opens in-app pages.
**If it goes wrong:** If the session already expired, any in-app page sends the user to log in.

## A8. View and edit the profile
**Start:** Sidebar → **Profile** (`profile.html`).
1. See company name, provider type (Resort, Hotel, Motel/Hostel, Homestay), phone, country of residence, address and "About your hotel". Email is shown read-only.
2. Change a field, for example the address.
3. Click **Save profile** → button shows "Saving…" (state Saving).
**End:** "Profile saved." above the form, fields show the saved values (state Saved).
**If it goes wrong:** Bad values show "Couldn't save. Fix 2 fields." and a message under each field, for example "Enter your company name." (state Validation error). **Discard changes** reloads the saved values. Local accounts can also change the password in the Password card; Google accounts see "You sign in with Google" instead (state Google account).

## A9. Upload a logo
**Start:** Profile page, Logo card.
1. Click **Upload a new logo** → file picker (PNG or JPG, up to 5 MB).
2. Pick a file → the portal resizes it to 256 × 256, compresses it and shows it in place of the old logo.
**End:** New logo shown on the Profile page and to guests.
**If it goes wrong:** A file that is too big or not PNG/JPG shows a message under the upload box. (Not drawn as its own mock state; uses the same `.err` pattern.)

## A10. Add or replace PayPal keys
**Start:** Profile page, PayPal card. (Changed 4 Dec, data model 4.14: "Connect with PayPal" was dropped because it couldn't send refunds from the hotel's own account.)
1. No keys yet: card shows **Not set up** and "Add PayPal keys to receive bookings. Until then your rooms don't show in search." (state No PayPal keys yet).
2. Paste the **Client ID** and **Secret** of the hotel's PayPal sandbox app → click **Check and save keys**.
3. The portal checks the keys with PayPal and reads the account's merchant ID, then saves the keys encrypted.
4. Card shows **Verified**, the date and the merchant ID. The keys are never shown again.
5. To change account: click **Replace keys** → dialog with the same two fields → **Check and replace**. Or **Keep current keys**.

**End:** Profile page with PayPal **Verified**. Guests pay into this account and refunds are sent from it.
**If it goes wrong:** PayPal rejects the keys → "PayPal didn't accept these keys. Copy both again from the same sandbox app." and nothing is saved (state PayPal keys rejected). When replacing, the old keys stay until the new ones pass.

## A11. View the subscription
**Start:** Profile page, PMS subscription card, or sidebar → **Subscription**.
1. Profile card shows status and active period. Click **View subscription** → `subscription.html`.
2. See status, days left, period, last PayPal order and payment history (state Active), or the expired banner (state Not active).
**End:** Subscription page.
**If it goes wrong:** An expired plan shows "Your PMS subscription is not active. It expired on 19 Jul 2026." (state Not active).

## A12. Pay the $200 subscription
**Start:** Subscription page (`subscription.html`).
1. Click **Pay $200.00 with PayPal** (Subscribe card when not active, Renew card when active) → "Taking you to PayPal…" (state Redirecting).
2. Approve or cancel the payment on PayPal (outside the portal). Mock: click **Mock: continue to PayPal result** → `payment-return.html`.
**End:** Back in the portal on the return page (A13).
**If it goes wrong:** **Cancel** on the redirect screen goes back to the subscription page with nothing charged.

## A13. Come back from PayPal
**Start:** PayPal sends the browser back to `payment-return.html`.
1. "Confirming your payment…" while the portal checks the result with PayPal (state Confirming).
2. Paid → "Payment received" with amount, new period (after a renewal: 20 Jul 2027 – 19 Jul 2028) and PayPal order (state Success). Click **Back to subscription** → status shows Active.
3. Cancelled → "Payment cancelled … nothing was charged" (state Cancelled). Click **Back to subscription** or **Try again with PayPal**.
**End:** Subscription page with the updated status.
**If it goes wrong:** PayPal approved but the payment couldn't be taken → "Payment failed … nothing was charged" with **Try again** (`payment-return.html?state=failed`). `payment-return.html` is the only return page.
