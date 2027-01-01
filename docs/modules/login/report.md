# Module report: Login

Card #137 · 30 Dec 2026

## What it does

A receptionist types an email or phone number and a password. If they are right, the server hands the browser a day pass, called a login token, that works for 15 minutes. The browser shows this pass each time it opens a hotel page, so the server knows which hotel is asking and shows only that hotel's data.

## Why it exists

Without it, nobody could open the bookings, properties or ratings pages on the live site, because the server could not tell which hotel was asking. The lock after too many wrong passwords stops someone from guessing.

## How it works

1. The login page sends the email or phone and the password to `POST /api/v1/auth/login`.
2. The server finds the account and checks that it isn't locked, then checks the password.
3. **Wrong password:** the server counts it in Redis. Five in 60 seconds lock the account for 15 minutes. It then unlocks by itself.
4. **Right password, account not activated:** the page says so and offers a new activation link.
5. **Right password, active account:** the server makes an encrypted token with the account's ID inside.
6. The browser keeps the token in memory and adds it to every call.
7. For each hotel page, the server opens the token, checks the 15 minutes and uses the account ID as the hotel's ID.
8. When the token runs out or the server refuses it, the user goes back to the login page. After login, they return to the page they wanted.

## Diagrams

Components (source: [c4-component.drawio](./c4-component.drawio)):

![Login components](./c4-component.drawio.png)

Logging in and opening a hotel page (source: [code-sequence.drawio](./code-sequence.drawio)):

![Login sequence](./code-sequence.drawio.png)

Open the `.drawio` files in draw.io to edit them, then export the pictures again.

## Key files

- [DefaultAuthService.java](../../../backend/src/main/java/com/roomscanner/provider/auth/internal/service/DefaultAuthService.java): `login` checks the details, `countWrongPassword` locks the account.
- [AuthTokenService.java](../../../backend/src/main/java/com/roomscanner/provider/auth/internal/service/AuthTokenService.java): makes the token (`issue`) and checks it (`decode`).
- [SecurityConfiguration.java](../../../backend/src/main/java/com/roomscanner/provider/platform/internal/SecurityConfiguration.java): says which addresses need a login.
- [useLogin.js](../../../frontend/src/features/auth/hooks/useLogin.js) and [LoginPage.jsx](../../../frontend/src/features/auth/pages/LoginPage.jsx): the login page.
- [session.js](../../../frontend/src/shared/api/session.js): keeps the token in memory.
- [client.js](../../../frontend/src/shared/api/client.js): adds the token to every call.
- [App.jsx](../../../frontend/src/App.jsx): sends visitors without a login to `/login`.

## Gotchas and decisions

- **The live server needs `AUTH_JWE_KEY`:** 32 random bytes from `openssl rand -base64 32`, the same for both backend copies. Without it, the app does not start. Changing it logs everyone out.
- **Reloading the page logs you out**, because the token is in memory only, as the card asks. After 15 minutes the user must log in again. Longer logins are card #37.
- **No log out button yet.** That is card #167. A token can't be cancelled before its 15 minutes are over.
- **Three messages, not one.** Card #137 asks for one, the mock shows three, and we followed the mock. Wrong details always give the same message, whether or not the account exists. Locked and not activated have their own messages, as in the mock.
- **No form token (CSRF token).** The login token travels in a header that browsers never add by themselves, so other sites can't use it.
- **If the login Redis is down**, logging in fails within half a second with "Something went wrong on our side", and pages for people already logged in keep working. After a long outage, logging in can take about 20 seconds to come back.
- **Someone who typed the wrong email can register again.** An account nobody activated gives up its phone number to the next registration, and its email once the link has expired.
- **Activation emails are sent at most once a minute** for each account.
- **If an activation email fails, what we just saved is undone**: a new account is removed, or the old link is put back. So trying again works.
- **Emails allow only letters, digits, "-" and "_" before the @**, as the requirements say. So `john.smith@…` is refused.
- **A slow mail server is given up on after 5 seconds**, and mail problems don't mark the whole site as down.
- **`DEV_PROVIDER_ID` is gone.** Register and log in locally instead. The fake CP gives every hotel the same example reviews.

## How to test it

Docker must be running.

```bash
cd backend && ./mvnw test
cd frontend && npm test
```

To try it by hand, follow "Log in" in [development.md](../../development.md).
`./scripts/smoke-fake-cp.sh` does the same by itself: it registers a hotel, opens the emailed link, logs in and loads its ratings.
