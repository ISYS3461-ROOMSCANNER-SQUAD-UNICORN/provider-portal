# How PP and CP prove who they are

Points marked **Ask CP** still need agreement with the CP team. Points marked **Not decided yet** are missing from our existing decisions.

## 1. Summary

Each backend proves who it is by sending **a JWT token** with every request. The sender signs it with its own private key, and the receiver checks it with the sender's public key. Nothing secret is shared between the teams. All traffic uses HTTPS, and each backend checks the token itself rather than relying on a proxy. This was already agreed with CP (decision D21, contract §3.3). What is left open is how keys are created, swapped and replaced (sections 3 and 11).

## 2. How CP proves it is CP

| Option | Good | Bad |
|---|---|---|
| Shared key in a header | Simplest to build | Never expires. Both sides hold the same secret, so either could pose as the other. One leak gives permanent access. |
| **JWT token (recommended, already agreed)** | No shared secret. Expires in about 1 minute. States who sent it, who it is for and what it may do. Uses the same library as login. | Keys must be swapped and replaced over time. Both servers' clocks must be roughly correct. |
| Client certificates (mutual TLS) | Proves which machine is calling | No expiry or permissions per request. Hard to use when a hosting router ends the HTTPS connection before our backend. |

**What our backend checks on every `/partner/v1/**` request:**

- The signing algorithm is set in our config. We never trust the one named in the token, and we reject `none` and `HS*`.
- The signature matches CP's public key.
- Sender (`iss`) is `CP_SERVICE`, audience (`aud`) is `PP_SERVICE`, and the permission (`scope`) covers this endpoint.
- The token has an expiry (`exp`) that has not passed. We allow up to 30 seconds of clock difference.
- A customer ID in the request body is never proof of identity (contract §3.3).

## 3. Keys: storing, changing, keeping them out of git

- **Who holds what:** PP keeps its own private key and CP's public key. CP does the reverse. Neither side ever sees the other's private key.
- **Format (Ask CP):** we propose RS256 with 2048-bit keys (ES256 also works), in PEM or JWK format, with a key ID (`kid`) in the token header.
- **Storage:** the private key is stored only as an environment variable or secret file given by the host. Locally it goes in `.env`, which git ignores. Public keys also come from config, so changing them needs no code change. Local, staging and production each use their own key pair.
- **Keeping it out of git:** we commit only `.env.example` with placeholders. We turn on GitHub secret scanning and push protection, and add a CI check using the broader PEM private-key pattern `BEGIN [A-Z ]*PRIVATE KEY`, covering labels such as `BEGIN RSA PRIVATE KEY`, `BEGIN EC PRIVATE KEY`, `BEGIN ENCRYPTED PRIVATE KEY`, and `BEGIN PRIVATE KEY`. If a private key ever reaches git, we treat it as leaked and replace it immediately.
- **Changing keys:**
  1. Create a new key pair and send CP the new public key.
  2. Both sides accept the old and the new key (told apart by `kid`).
  3. Start signing with the new key.
  4. After one token lifetime, remove the old key.

  Change keys every 6 months, and straight away if a leak is suspected.
- **Ask CP:** how public keys are sent to each other and how both sides confirm they are genuine, for example by comparing fingerprints (issue context: #130; #137 also notes key exchange).

## 4. HTTPS

- Every call between PP and CP uses `https://`, and the live connection uses `wss://`.
- **Decided (D32):** PP uses rented VPS hosting, with Caddy handling HTTPS certificates and proxying application traffic to the backend. Caddy's web ports are exposed, while the backend and data services are not directly reachable from the internet. The backend still checks partner JWTs itself.
- Caddy serves public application traffic on ports 80 and 443. SSH on port 24700 is a separate administrative exception. The backend and data services expose no public ports.
- Outside local development, the app refuses to start if a partner address does not start with `https://`. Certificate checks are never turned off.
- Caddy will restrict partner API calls to CP's server IP as an additional network filter. This does not replace JWT authentication: the backend still validates every partner token. CP's IP address still needs confirmation.

## 5. What we reply when the token is missing or wrong

| Situation | Status | Body |
|---|---|---|
| No token, badly formed, wrong signature, wrong algorithm, expired, wrong sender or audience | **401** | Contract error `UNAUTHORIZED`, a general message, and a `correlationId` |
| Token is valid but its permission does not cover this endpoint | **403** | **Ask CP:** the contract has no error code for this. We propose `FORBIDDEN`. |

- The 401 message is the same for every cause, so a caller cannot learn which check failed. The real cause is written to our log with the `correlationId`. Tokens are never logged. Repeated failures are logged as warnings.
- The current scaffold returns an **empty** 401. Card B5 must replace it with a handler that returns the contract's error JSON, and add a handler for 403.

## 6. Securing the live link ("event top two")

**Decided in contract §5.13:**

- Only CP's backend connects. Browsers never do.
- CP sends its token in the connect message. PP checks it before accepting, and only `CP_SERVICE` is allowed.
- CP may subscribe only to `/user/queue/event.recommendations`.
- PP closes the connection after 1 hour, and CP reconnects with a new token.
- Replies go only to CP and contain no customer data.

**Our additions:**

- The token is not in the HTTP handshake, so the HTTP rules must let `/partner/v1/live` through. A check on the connect message is then our only gate. It validates the token as in section 2. If the token is bad, it sends an error and closes the connection.
- Close any connection that sends no connect message within a few seconds. **Ask CP:** reject browser-origin connections if its STOMP client does not use a browser `Origin` header. This is a local proposal to reject browser-origin connections, not a proposal to reject every STOMP handshake that carries an `Origin` header.
- Allow only sending to `/app/events.recommendation-requests`. Anything else gets an error and a closed connection. Limit message size and message rate per connection.
- The token is checked only when the connection opens. The 1-hour limit keeps this safe enough.

## 7. How CP knows our notices come from us

PP signs every booking-outcome call (BOOK-04) with its own private key. The sender is `PP_SERVICE`, the audience is `CP_SERVICE`, there is a notification permission, and the token lasts about 1 minute. CP checks it the same way as in section 2 and replies 401 if it fails.

- Retries can be up to 10 minutes apart with no limit (D20), so **every attempt needs a new token**. The `eventId` and the content stay the same.
- If CP answers 401 or 403, for example because of a key mismatch, PP treats the notice as not delivered. It writes a warning in the log at the first refusal (#217) and keeps retrying (D20). **Ask CP** to confirm this.
- The token does not sign the message body. HTTPS protects the body in transit. Adding a body hash to the token is possible but not recommended now.

## 8. How we stop the same request being processed twice

All of this is already decided (D19, D20, contract v0.5).

| Call | Rule |
|---|---|
| Create booking (BOOK-01) | The database enforces a unique `requestId` and a unique payment reference, inside the room lock. Same ID and same details returns the stored answer. Same ID with different details returns 409 `DUPLICATE_REQUEST_CONFLICT`. A payment already used returns 409 `PAYMENT_ALREADY_USED`. |
| Cancel booking (BOOK-03) | CP's cancel `requestId` is stored as unique. A resend returns the same result. Different details return 409. |
| Booking notices (BOOK-04) | CP ignores an `eventId` it has seen and keeps only the highest `version`. A repeat returns `accepted: true` without notifying the customer again. |
| Event request (EVENT-01) | CP resends with the same `requestId`. PP works out the answer again. CP ignores a `requestId` it already handled. |
| Stolen token | It works for at most about 1 minute. For calls that move money, the database rules above make a replay harmless. We do not keep a list of used token IDs for now (**Ask CP**). |

## 9. Receptionist login: recap

`decisions.md` records **no decision** on the login token, lockout or logout. The scaffold uses no sessions, and form login, HTTP Basic and logout are turned off. Card S1 supplies the real login. D22 already sets up a Redis instance for logins, with a disk.

| Topic | Status | Proposal for S1 (check against PP-LOGIN-M01 to M04) |
|---|---|---|
| No sessions, no form login or Basic login | Decided (in the scaffold) | Keep |
| Login token | Required by the login card | A 15-minute JWE held in the receptionist's memory and sent in the `Authorization` header. There is no refresh token. |
| Lockout | Required by the login card | Track failed attempts in a 5-failure/60-second sliding window per account, combining email and phone attempts. Lock the account for 15 minutes; the lock expires automatically. Show the same generic login failure message for a wrong password, unknown account or locked account. |
| Logout | Required by the login card | Put the token ID (`jti`) on the Redis revocation list. Check the revocation list on every authenticated receptionist request. |
| Keeping logins and partner calls apart | Proposed | Two separate security setups: one for `/partner/v1/**` (service tokens) and one for the receptionist API. They use different keys and audiences, so a receptionist token cannot call a partner endpoint, and the reverse. |

## 10. Questions from the #127 review

**Should we turn CSRF off? Yes for the token API, with one condition.** CSRF attacks work because browsers send cookies automatically. A token in the `Authorization` header is not sent automatically.

- `/partner/v1/**`: turn CSRF off. No browser is involved.
- Receptionist API: turn CSRF off because the 15-minute JWE is held in memory and sent in the `Authorization` header; no refresh-token cookie is used.

**Why users see "not logged in" instead of the real error.** The rule `anyRequest().denyAll()` also blocks Spring's own internal step to the `/error` page. That step has no login, so it gets the 401 reply and hides the real error. The fix:

- Add `.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()` **before** `denyAll()`. Keep `denyAll()` as the default.
- Set `server.error.include-stacktrace=never` and `server.error.include-message=never`.
- Add a `@RestControllerAdvice` that returns the contract's error body (`code`, `message`, `correlationId`).

## 11. Changes to raise with CP

1. Signing algorithm, key format and `kid`. We propose RS256 and PEM or JWK.
2. How keys are swapped and confirmed, how they are replaced with an overlap, and separate keys per environment. Contract §10 says credential set-up is still to arrange.
3. Token contents: add `iat` (issue time), set a lifetime limit (about 1 minute normally, 5 minutes at most), allow 30 seconds of clock difference, and name the `scope` values for each group of endpoints. Contract §3.3 says only "role/permissions".
4. Add a `FORBIDDEN` (403) error code to §3.5 and say when 401 and 403 are used.
5. BOOK-04: state that each retry uses a new token, and that PP keeps retrying and raises an alert if CP answers 401 or 403.
6. §5.13: describe the error message sent for an invalid or expired token, and what CP sees when PP closes the connection after 1 hour.
7. Optional, not proposed: a list of used token IDs (`jti`), and a body hash in the token.
