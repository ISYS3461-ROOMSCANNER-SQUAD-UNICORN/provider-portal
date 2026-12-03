# S1 Data Model: Accounts, Security & PMS

**Slice scope:** Registration, activation, login, lockout, refresh tokens, Google sign-in, provider profile + logo, and annual PMS subscription.  
**Source of truth:** [entities-rationale.md](../entities-rationale.md) (§2.1, §3, §4.3–4.6, §4.15, §7, §8) and [entities-erd.drawio.png](../diagrams/entities-erd.drawio.png).  
**27 Nov data-model update:** The `activation_token` table was removed; the activation link is now stored as `activation_token_hash` and `activation_expires_at` directly on `provider_account`.

---

## 1. Tables Owned by S1 (Main PostgreSQL Database)

### `provider_account` (Auth module)

Holds the provider's login identity (`id`, `email`, `phone`, `country_of_residence`, `company_name`, `address`, `password_hash`, `auth_provider`, `google_subject`, `status`, `activation_token_hash`, `activation_expires_at`, `created_at`, `updated_at`). It exists because the SRS requires one account per accommodation provider, used by the receptionist, with login credentials kept separate from public profile details. It links to `country` (via `country_of_residence`) and is referenced by `refresh_token`, `provider_profile`, `pms_subscription`, and (in other slices) `branch`, `discount_package`, and `provider_payment_account`.

- **SRS features:** §2.1 Registration (`PP-REG-S01`–`S04`, `M01`–`M03`, `U01`–`U02`), §2.2 Login & sessions (`PP-LOGIN-S01`–`S02`, `M01`–`M04`, `U01`–`U02`), §2.3 Profile contact edits (`PP-PROFILE-S01`). *(Read by §2.5 Search in S3 for `company_name`.)*
- **Google sign-in (S07, `PP-REG-U01`/`U02`):** `auth_provider` (`LOCAL` or `GOOGLE`) records how the account signs in. Google accounts are looked up by `google_subject` (Google's permanent user ID, which never changes even if the user's Gmail address does), start with `status = ACTIVE` (no activation email needed), and leave `password_hash` `NULL`—making local-password login impossible by construction. Google sign-in is refused if the email already belongs to a password account; we do not automatically link the accounts. Half-finished Google sign-ups are held in a short signed pass until required fields are submitted, so no incomplete rows exist.
- **Activation link (27 Nov change):** `activation_token_hash` (SHA-256 hash, never the raw token) and `activation_expires_at` (24 hours) hold the single active link. Resending overwrites both fields (invalidating the old link); activation sets `status = ACTIVE` and clears both.
- **Choice made vs. rejected:** We separated `provider_account` from `provider_profile` (E01) and placed `auth_provider` + `google_subject` directly on `provider_account` (with no `role` column, as every account has the single role `PROVIDER`). We rejected a single wide account/profile table (mixes `password_hash` with public data) and a separate `sso_identity` table (unnecessary for a single SSO provider), as well as a separate `activation_token` table (only added unused link history) or storing activation links in Redis (a restart would strand unactivated accounts).

### `refresh_token` (Auth module, Stretch S06)

Holds long-lived (7-day), single-use session refresh tokens (`id`, `account_id`, `token_hash`, `expires_at`, `revoked_at`, `created_at`). It exists so both local and Google SSO sessions can renew short-lived (15-minute) JWE access tokens without re-entering credentials (`PP-LOGIN-U02`) while supporting logout and reuse detection (`PP-LOGIN-M03`). It links to `provider_account` (via `account_id`).

- **SRS features:** §2.2 Login & session handling (`PP-LOGIN-U02`, `PP-LOGIN-M03`).
- **Choice made vs. rejected:** We store hashed refresh tokens in PostgreSQL so active sessions survive a Redis restart and a reused (potentially stolen) token can revoke all of the account's refresh rows. We rejected keeping refresh tokens only in Redis (a flush would log everyone out, and `PP-LOGIN-M04` reserves the dedicated login Redis for revocation checks). Access tokens themselves are stateless JWEs and are not stored in the database.

### `provider_profile` (Profile module)

Holds the provider's public accommodation profile (`account_id`, `category`, `description`, `logo_path`, `updated_at`). It exists to represent the four SRS provider categories (`RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY`), public description, and resized/compressed 256×256 logo (`PP-PROFILE-M01`) outside the registration form and login table. It links 1:1 to `provider_account` (its primary key `account_id` is also its foreign key).

- **SRS features:** §2.3 Provider profile management (§2.3 intro, `PP-PROFILE-S01`, `PP-PROFILE-M01`). *(Read by §2.5 Search and §2.10 Event recommendations in S3.)*
- **Choice made vs. rejected:** We used `account_id` as a shared primary/foreign key to enforce "exactly one profile per account" in the schema, stored `category` at the provider level (matching SRS §2.3 and `PP-ROOM-S06`), and stored logo files in Cloudflare R2 with only the file key (`logo_path`) in PostgreSQL (A09). We rejected a separate surrogate key (needs an extra unique constraint) and storing image binaries in the database (bloats backups and queries).

### `pms_subscription` (Payment module)

Holds one row per $200/year PMS subscription purchase (`id`, `provider_id`, `amount`, `currency`, `paypal_order_id`, `status`, `period_start`, `period_end`, `created_at`). It exists to record the PayPal payment (`PENDING`, `ACTIVE`, `FAILED`) and display the provider's subscription status and active period on the profile page (`PP-PMS-S01`). It links to `provider_account` (via `provider_id`). *(Cross-squad PMS data sharing, `PP-PMS-S02`, is out of scope per S10.)*

- **SRS features:** §2.9 Provider paid PMS subscription (`PP-PMS-S01`).
- **Choice made vs. rejected:** We derive expiration at query time (`status = ACTIVE` and `period_end >= today`) rather than storing an `EXPIRED` status, which we rejected because it would require a scheduled job to flip statuses and would be stale until that job ran.

---

## 2. Database-Enforced Rules (Rationale §7)

| Rule | Enforced in PostgreSQL by |
|---|---|
| No two accounts share an email, phone, or Google identity | `UNIQUE` constraints on `provider_account.email` (lower-cased), `phone`, and `google_subject` |
| Activation token hashes are unique | `UNIQUE` constraint on `provider_account.activation_token_hash` |
| Country of residence is a valid seeded country | Foreign key `provider_account.country_of_residence → country(code)` |
| A provider has exactly one profile | `provider_profile.account_id` is both `PK` and `FK → provider_account(id)` |
| Refresh tokens are unique and belong to an account | `UNIQUE` on `refresh_token.token_hash`; `FK account_id → provider_account(id)` |
| One PayPal payment activates at most one PMS year | `UNIQUE` on `pms_subscription.paypal_order_id`; `FK provider_id → provider_account(id)` |

---

## 3. What Lives in Login Redis Instead of a Table (`PP-LOGIN-M02`, `PP-LOGIN-M04`)

Short-lived security state lives in a **dedicated `Redis: login` instance** configured with append-only persistence (survives restarts) and `noeviction` (never drops keys, so a revoked token cannot be resurrected):

- **`revoked:{tokenId}` = `1`** (TTL: remaining JWE lifetime, max **15 min**): Access-token blacklist written on logout and checked on every authenticated request (`PP-LOGIN-M03`/`M04`).
- **`login-fail:{accountId}` = count** (TTL: **60 s** from first failure): Tracks wrong-password attempts per account so email and phone failures share the same 5-attempt limit (`PP-LOGIN-M02`).
- **`lockout:{accountId}` = `1`** (TTL: **15 min**): Written on the 5th failure within 60 s and checked before password verification. **Lockout & recovery policy (`PP-LOGIN-M02`):** the account is locked for **15 minutes** and unlocks automatically when the key expires.
- **`oauth-state:{state}` = return target** (TTL: **10 min**): Stores Google SSO state outside backend memory so either backend copy can complete the callback (S04, S07).

If `Redis: login` is unavailable, authenticated requests and logins fail closed with `503` ("temporarily unavailable") rather than guessing revocation status. *(Partner passes, D21, are also not stored in a table; they are verified by signature using configured public keys.)*
