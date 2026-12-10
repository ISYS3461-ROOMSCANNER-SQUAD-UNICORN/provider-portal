# S1 Functional Actions & UI Flows: Accounts, Security & PMS

This document defines what the **Receptionist** (the sole user role in the Provider Portal) can do in **Slice 1 (S1)** and how they move through the UI for each action.

> [!NOTE]
> **Confirmed vs. Assumed / Proposed:**
> - **Confirmed** items are grounded in `docs/report/s1-data.md`, `docs/report/s1-walkthrough.md`, and the S1 SRS requirements (`PP-REG-*`, `PP-LOGIN-*`, `PP-PROFILE-*`, `PP-PMS-S01`).
> - **Proposed / Assumed** items (such as frontend mock URL paths, exact button labels, and minor UI copy not fixed by the backend `/api/v1` contract) are explicitly marked as **(Proposed)**.

---

## 1. Screen & Route Overview

| Action Area | Screen Name | Mock URL Path | Status |
|---|---|---|---|
| Registration | Register | `/register` | Proposed |
| Activation | Activate Account | `/activate` (e.g. `/activate?token=...`) | Proposed |
| Password & Google Sign-In | Log In | `/login` | Proposed |
| Google Sign-Up Completion | Complete Google Registration | `/auth/google/complete` | Proposed |
| Profile & Logo Management | View & Edit Profile | `/profile` | Proposed |
| PayPal Account Details | PayPal Account Settings | `/profile/paypal` | Proposed |
| PMS Subscription | PMS Subscription & Payment | `/subscription` | Proposed |
| PMS Payment Return | Payment Result (Success / Cancel) | `/subscription/return` | Proposed |

---

## 2. Registration & Email Activation

**Requirement IDs:** `PP-REG-S01`, `PP-REG-S02`, `PP-REG-S03`, `PP-REG-S04`, `PP-REG-M01`, `PP-REG-M02`, `PP-REG-M03`

### 2.1 Register a New Account
- **Screen:** Register (`/register` — *Proposed*)
- **Starting State:** Unauthenticated receptionist visits `/register` (or clicks "Create an account" from `/login`).
- **Step-by-Step Flow:**
  1. The receptionist enters all required fields:
     - **Email**
     - **Phone number**
     - **Country of residence** (selected from seeded valid countries)
     - **Company name**
     - **Address**
     - **Password** and **Repeat password**
  2. The receptionist clicks **Register** (*Proposed*).
  3. The UI sends the registration request to `/api/v1` Auth controller.
  4. On success, the backend saves a `PENDING_ACTIVATION` account (with password hash, activation-token hash, and 24-hour expiry) and sends an activation email via SMTP.
  5. **UI Display & Next Step:** The UI displays a confirmation message instructing the receptionist to check their email for the activation link, with an option to **Resend activation email** (*Proposed*).
- **Validation & Error States:**
  - **Missing required fields / password mismatch:** Client-side or `VALIDATION_FAILED` error highlights the relevant fields.
  - **Invalid phone number:** The number must have a valid international dialing code followed by fewer than 13 digits; it is stored in E.164 form. Backend returns `VALIDATION_FAILED` for `phone`, and the UI displays a phone validation error.
  - **Duplicate email:** Backend rejects the request; UI displays an error indicating the email is already registered.
  - **Duplicate phone:** Backend rejects the request as a repository-wide database decision; this is not specified by `PP-REG-S02`.

### 2.2 Activate Account & Resend Link
- **Screen:** Activate Account (`/activate?token=...` — *Proposed*)
- **Starting State:** Receptionist clicks the activation link in their email.
- **Step-by-Step Flow:**
  1. The `/activate` page reads the raw `token` from the URL query parameter and submits it to the Auth controller.
  2. The backend hashes the token, matches it against `activation_token_hash` on `provider_account`, verifies it has not expired (24-hour window), sets `status = ACTIVE`, and clears both activation-token fields.
  3. **UI Display & Next Step:** The UI displays an **Account activated** confirmation and a button/link to **Log in** (`/login`).
- **Important S1 States (Invalid or Expired Activation):**
  - **Invalid or already-used token:** UI displays an error stating the activation link is invalid or has already been used, and offers a **Resend activation email** action (*Proposed*).
  - **Expired token (>24 hours):** UI displays an error stating the activation link has expired and offers **Resend activation email** (*Proposed*).
  - **Resend behavior:** Requesting a resend generates a new token and overwrites `activation_token_hash` and `activation_expires_at`, **invalidating any previous link**.

---

## 3. Password & Google Sign-In

**Requirement IDs:** `PP-LOGIN-S01`, `PP-LOGIN-S02`, `PP-LOGIN-M01`, `PP-LOGIN-M02`, `PP-LOGIN-M03`, `PP-LOGIN-M04`, `PP-LOGIN-U01`, `PP-LOGIN-U02`, `PP-REG-U01`, `PP-REG-U02`

### 3.1 Password Sign-In
- **Screen:** Log In (`/login` — *Proposed*)
- **Starting State:** Unauthenticated receptionist visits `/login`.
- **Step-by-Step Flow:**
  1. The receptionist enters their **Email or Phone number** and **Password**.
  2. The receptionist clicks **Log in** (*Proposed*).
  3. Backend checks `lockout:{accountId}` in `Redis: login` first, then verifies the password hash.
  4. On success, backend issues a **15-minute JWE access token** and a **7-day refresh token** (stored as a hash in `refresh_token`).
  5. **UI Display & Next Step:** The receptionist is redirected to the main portal (e.g., `/profile` or dashboard — *Proposed*).
- **Validation & Error States:**
  - **Wrong password:** Increments `login-fail:{accountId}` in `Redis: login`; email and phone failures count together. UI displays an invalid credentials message.
  - **Unactivated account (`PENDING_ACTIVATION`):** Login is refused; UI prompts the receptionist to activate their account first (with a resend option — *Proposed*).
  - **Redis unavailable:** Backend fails closed with `503` ("temporarily unavailable"); UI shows a temporary service unavailable message.

### 3.2 Google Sign-In & Sign-Up Completion
- **Screen:** Log In (`/login` — *Proposed*) → Google OAuth → Complete Google Registration (`/auth/google/complete` — *Proposed*)
- **Starting State:** Receptionist clicks **Sign in with Google** on `/login`.
- **Step-by-Step Flow:**
  1. Auth stores `oauth-state:{state}` in `Redis: login` (10-minute TTL) and redirects the browser to Google OAuth2/OpenID Connect.
  2. Receptionist authenticates at Google; Google redirects back with `code` and `state`.
  3. Backend verifies `state` in Redis and exchanges `code` for Google's verified email and permanent `google_subject`.
  4. **Branch A — Existing Google account:** Matched by `google_subject`. Backend issues JWE access + 7-day refresh tokens and redirects to the portal.
  5. **Branch B — New Google user:** Backend issues a short-lived signed pass holding the incomplete sign-up and redirects to `/auth/google/complete` (*Proposed*).
     - The receptionist fills in the remaining required details (phone, country of residence, company name, address) and clicks **Complete registration** (*Proposed*).
     - Backend creates `provider_account` with `status = ACTIVE`, `auth_provider = GOOGLE`, and `password_hash = NULL` (no activation email needed), then issues JWE access + 7-day refresh tokens.
- **Important S1 States:**
  - **Password-account conflict:** If the Google email already belongs to a `LOCAL` password account, sign-in is **refused** (accounts are not automatically linked). The UI displays: **“This email is registered with a password. Log in with your password.”** (Confirmed in `s1-walkthrough.md`).

---

## 4. Login Lockout & Session / Logout Behavior

**Requirement IDs:** `PP-LOGIN-M02`, `PP-LOGIN-M03`, `PP-LOGIN-M04`, `PP-LOGIN-U02`

### 4.1 Login Lockout
- **Trigger:** Five failed password attempts within **60 seconds** (shared across email and phone for the same `accountId`).
- **Backend State:** `lockout:{accountId}` is written in `Redis: login` with a **15-minute TTL**.
- **UI Behavior:**
  - Further login attempts are rejected while `lockout:{accountId}` exists.
  - The UI displays a lockout notice informing the receptionist that the account is temporarily locked and they can try again after **15 minutes** (automatic unlock on TTL expiry).

### 4.2 Session Renewal & Logout
- **Token Renewal (`PP-LOGIN-U02`):**
  - When the 15-minute JWE access token expires, the frontend automatically sends the 7-day refresh token to rotate and obtain a new token pair.
  - If an already-used refresh token is replayed (theft detection), all `refresh_token` rows for that account are revoked and the receptionist is forced back to `/login`.
- **Logout (`PP-LOGIN-M03`):**
  - Receptionist clicks **Log out** in the shared navigation (*Proposed*).
  - Backend blacklists the access-token ID in `Redis: login` (`revoked:{tokenId}`, max 15-min TTL) and revokes the `refresh_token` row in PostgreSQL.
  - UI clears local session state and redirects to `/login`.

---

## 5. Profile & Logo Management

**Requirement IDs:** `PP-PROFILE-S01`, `PP-PROFILE-M01`

- **Screen:** View & Edit Profile (`/profile` — *Proposed*)
- **Starting State:** Authenticated receptionist navigates to `/profile`.
- **Step-by-Step Flow:**
  1. **View Profile:** UI displays account contact details (`email`, `phone`, `country_of_residence`, `company_name`, `address` from `provider_account`) and public profile details (`category`, `description`, `logo_path` from `provider_profile`).
  2. **Edit Profile:** Receptionist updates editable fields (e.g., contact details, `category` — one of `RESORT`, `HOTEL`, `MOTEL_HOSTEL`, `HOMESTAY` — and `description`) and clicks **Save changes** (*Proposed*).
  3. **Upload Logo (`PP-PROFILE-M01`):** Receptionist selects an image file of at most **5 MB per upload** and clicks **Upload logo** (*Proposed*). Backend resizes/compresses the image to **256×256 WebP**, stores it in Cloudflare R2, and saves `logo_path` in `provider_profile`.
  4. **UI Display & Next Step:** UI shows a success toast/banner and renders the updated profile and 256×256 logo preview.
- **Validation & Error States:**
  - An invalid image or file larger than **5 MB per upload** displays a validation error on the logo upload control (*Proposed*).
  - Missing required profile fields or invalid contact details show inline `VALIDATION_FAILED` errors.

---

## 6. PayPal Account Details

**Requirement IDs:** `PP-PROFILE-*` / Payment account setup (*Assumed S1 UI screen per `frontend/src/shared/mocks/README.md`*)

- **Screen:** PayPal Account Settings (`/profile/paypal` — *Proposed*)
- **Starting State:** Authenticated receptionist navigates to PayPal Account from `/profile` or navigation (*Proposed*).
- **Step-by-Step Flow:**
  1. If keys have not been configured, the receptionist enters the PayPal sandbox app **client ID** and **client secret**. No PayPal email is requested.
  2. The receptionist submits the keys for verification and storage (*Proposed* UI action).
  3. Payment verifies the keys with PayPal, reads the account's merchant ID, encrypts the keys, and stores the keys and verified merchant ID.
  4. **UI Display & Next Step:** After successful verification, the profile shows **“PayPal verified”** and a **“Replace keys”** option (*Proposed* UI labels). It does not display the client secret or a PayPal email.

---

## 7. PMS Subscription Status & Payment

**Requirement IDs:** `PP-PMS-S01`

### 7.1 View Subscription Status & Initiate Payment
- **Screen:** PMS Subscription (`/subscription` — *Proposed*, also surfaced on `/profile` per `s1-data.md`)
- **Starting State:** Authenticated receptionist navigates to `/subscription`.
- **Step-by-Step Flow:**
  1. **View Status:** UI displays the current `pms_subscription` status (`ACTIVE`, `PENDING`, `FAILED`, or none/expired — derived at query time from `status = ACTIVE` and `period_end >= today`) and the active period (`period_start` to `period_end`).
  2. **Initiate Payment:** If no active subscription exists (or when renewing), the receptionist clicks **Pay $200 with PayPal** (*Proposed*).
  3. Backend creates a `PENDING` `pms_subscription` row ($200 USD) and redirects the receptionist to PayPal Checkout.

### 7.2 Payment Return (Success / Cancel)
- **Screen:** Payment Return (`/subscription/return` — *Proposed*)
- **Important S1 States:**
  - **Payment Success:** PayPal redirects back with order confirmation. Backend captures/verifies the `paypal_order_id`, marks `pms_subscription.status = ACTIVE`, and sets `period_start` and `period_end` (1 year). UI displays a **Payment successful** confirmation with the new active period and a link back to `/subscription` or `/profile`.
  - **Payment Cancel / Failure:** If the receptionist cancels at PayPal or payment fails, `pms_subscription` remains `PENDING` or is marked `FAILED`. UI displays a **Payment cancelled / failed** message with a **Try again** button returning to `/subscription`.
