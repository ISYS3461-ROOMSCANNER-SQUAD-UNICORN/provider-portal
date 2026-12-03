# Slice 1 Walkthrough: Register, Activate, and Log In (M1-P02)

This walkthrough traces **register → activate by email → log in (password and Google sign-in)** through the auth UI, backend components, and data stores. Account and token fields are shown in the [ER Diagram](../diagrams/entities-erd.drawio). Website auth operations are internal to Provider Portal and use the `/api/v1` API.

## 1. Register & Activate by Email

1. **Submit registration form:** The receptionist enters email, phone, country of residence, company name, address, password, and repeat password; all fields are required. The request travels through **features/auth UI → hook → service → Auth controller**.
2. **Validate and save account:** The **Auth controller → Auth service → Auth repository** validates required values and rejects duplicate email or phone. The repository saves a `PENDING_ACTIVATION` account in the **main database** with the password hash, activation-token hash, and a 24-hour expiry.
3. **Send activation email:** The **Auth service → Email Service [SMTP]** sends an activation link containing the raw token to the receptionist. Only the token hash is stored in the main database.
4. **Open activation link:** The receptionist opens the link in **features/auth UI**. The callback travels through **hook → service → Auth controller → Auth service → Auth repository**.
5. **Activate account:** The repository loads the account from the **main database**. Auth hashes the submitted token, checks its hash and expiry, marks the account `ACTIVE`, and clears both activation-token fields. Resending creates a new token and invalidates the previous link.

## 2. Log In with Password, Lockout & Token Renewal (S06)

1. **Submit login:** The user submits an email or phone number and password through **features/auth UI → hook → service → Auth controller**.
2. **Check lockout and verify credentials:** The **Auth controller → Auth service → Auth repository** loads the account from the **main database** and checks `lockout:{accountId}` in **Redis: login** first. A wrong password increments `login-fail:{accountId}` in Redis with a 60-second TTL; failures by email and phone count together. The proposed rule locks the account for 15 minutes after five failures in 60 seconds.
3. **Issue tokens (S06):** On successful authentication, Auth returns a JWE access token valid for 15 minutes and a refresh token valid for 7 days. The **Auth repository** stores only the refresh-token hash in `refresh_token` in the **main database**.
4. **Renew or revoke tokens (S06):** When the access token expires, **features/auth UI → hook → service → Auth controller → Auth service → Auth repository** validates the refresh-token hash in the main database, rotates it, and returns a new token pair. Reuse of an already-used refresh token is treated as theft and revokes all refresh-token rows for that account. On logout, Auth blacklists the access-token ID in **Redis: login** until expiry and revokes that refresh-token row in the main database. An already-issued access token can remain usable for up to 15 minutes.

## 3. Log In with Google Sign-In (S07)

1. **Start Google sign-in:** The user starts sign-in through **features/auth UI → hook → service → Auth controller → Auth service**. Auth stores `oauth-state:{state}` in **Redis: login** with a 10-minute TTL and redirects the browser to Google.
2. **Authenticate at Google (outside system):** The browser authenticates with Google using OAuth2/OpenID Connect. Google redirects back with `code` and `state` to the Provider Portal auth flow.
3. **Complete registration details:** The **Auth controller → Auth service** verifies the OAuth state in Redis and exchanges the code for Google's verified email and permanent subject ID. A short-lived signed pass holds the incomplete sign-up while the user provides required details; no provider account is saved yet.
4. **Create or find the account:** Once details are complete, the **Auth service → Auth repository** creates an account in the **main database** with `status = ACTIVE`, `auth_provider = GOOGLE`, and no password. Existing Google accounts are found by `google_subject`, not email. If the email already belongs to a password account, sign-in is refused with “This email is registered with a password. Log in with your password.” Accounts are not automatically linked. A successful sign-in receives JWE access and 7-day refresh tokens; the refresh-token hash is saved in the main database.

## 4. What Can Go Wrong (D26)

- **Invalid phone number:** If registration submits a 14-digit phone number that exceeds the allowed length, Auth returns `VALIDATION_FAILED` with a `details[]` entry for `phone`. The auth UI shows the user: **“Phone number is too long.”**
- **Account lockout:** After the proposed fifth failed login within 60 seconds, Auth rejects further attempts while `lockout:{accountId}` exists in Redis: login. The user sees that the account is temporarily locked and can try again after 15 minutes.
