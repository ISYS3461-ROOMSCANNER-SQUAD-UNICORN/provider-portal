# Slice 1 Walkthrough: Register, Activate, and Log In (M1-P02)

This walkthrough traces **register → activate by email → log in (password and Google sign-in)** across the [Backend Container Diagram](../diagrams/backend-container.drawio) and [ER Diagram](../diagrams/entities-erd.drawio).

Website auth traffic is under `/api/v1/**`. Individual authentication and registration routes are TBD and remain this team's internal responsibility. The interface names and frontend/backend component names below are implementation assumptions, not established API or component contracts.

## 1. Register & Activate by Email

1. **Submit registration form:** In the frontend, the receptionist submits email, phone, country, company name, address, password, and repeat password. All fields are required. The frontend sends the data to the Auth website API under `/api/v1/**`; the individual route is TBD.
2. **Validate and save account:** The backend validates the fields, hashes the password, generates an activation token, stores only a hash of that token with a 24-hour expiry, and inserts a pending row in `provider_account` in the main database.
3. **Send activation email (outside system):** The backend asks the email service to deliver the activation link containing the raw token to the receptionist's inbox. The email transport protocol is not defined.
4. **Open activation link:** The receptionist opens the activation link in the frontend. The activation callback route and HTTP method are TBD.
5. **Activate account:** The backend hashes the submitted token, verifies it against the stored hash and expiry, marks the account active, and clears both activation-token fields. A resend generates a new token and overwrites the existing fields, invalidating the previous link.

## 2. Log In with Password, Lockout & Token Renewal (S06)

6. **Submit login:** In the frontend, the user submits an email or phone number plus password. The request goes to the Auth website API under `/api/v1/**`; the individual route is TBD.
7. **Check lockout and verify credentials:** The backend checks `lockout:{accountId}` in Redis before verifying the password. A wrong password increments `login-fail:{accountId}` with a 60-second TTL. The count combines failures for the account's email and phone. On the fifth failure, the proposed rule writes `lockout:{accountId}` with a 15-minute TTL and rejects further attempts.
8. **Issue access and refresh tokens (S06):** On success, the backend issues a JWE access token with a 15-minute lifetime and a refresh token that lasts 7 days. Only the refresh-token hash is stored in `refresh_token` in the main database.
9. **Renew access token (S06):** When the access token expires, the frontend calls the Auth refresh operation; the route is TBD under `/api/v1/**`. The backend validates the refresh-token hash, rotates the token, and returns a new access-and-refresh pair. Reusing an already-used refresh token is treated as theft: all refresh-token rows for that account are revoked. The old access token remains usable for up to 15 minutes. On logout, the access-token ID is blacklisted in Redis until expiry and the refresh-token row is revoked.

## 3. Log In with Google Sign-In (S07)

10. **Start Google sign-in:** The frontend starts Google sign-in and receives a Google callback. The start and callback routes are TBD under `/api/v1/**`. The backend stores `oauth-state:{state}` in Redis with a 10-minute TTL and redirects the browser to Google.
11. **Authenticate at Google (outside system):** The browser authenticates with Google using OAuth2/OpenID Connect. Google redirects back with `code` and `state`.
12. **Complete registration details:** The backend verifies the OAuth state and exchanges the code for Google's verified email and permanent subject ID. Until the form is complete, the incomplete sign-up is held in a short-lived signed pass; it is not yet stored as a provider account.
13. **Create or find the account:** Once the details are complete, the backend creates the account with `status = ACTIVE`, `auth_provider = GOOGLE`, and no password. The account is found by `google_subject`, not email. If the email belongs to an existing password account, sign-in is refused; the design does not automatically link accounts or create a password account through the callback. The created account receives JWE access and 7-day refresh tokens.

## 4. What Can Go Wrong (D26)

- **Invalid input on registration or login:** D26 fixes the error name `VALIDATION_FAILED` for invalid or missing fields and supports a `details[]` array listing them. The exact website HTTP status is TBD; a partner API 400 example should not be assumed for this internal auth route. The frontend displays the field-level details.
