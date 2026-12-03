# Quality Justification: Security (M1-P03)

## Advantages

1. **Dedicated login Redis for revocation and account lockout (`Redis: Login`, `Auth` module, PP-LOGIN-M02 / PP-LOGIN-M04)**  
   Separating `Redis: Login` from `Redis: Cache` means flushing cached ratings cannot log users out or clear active lockouts. `Auth` checks the access-token blacklist on every logged-in request. Five failed login attempts for the same account within 60 seconds trigger a lockout; email and phone attempts for that account add up. The proposed lockout duration is 15 minutes, not a confirmed requirement. If login Redis is unavailable, logins and logged-in requests fail closed with `503` because the blacklist cannot be checked.
   *Concrete example:* When a receptionist logs out, `Auth` adds the access-token ID to the blacklist in `Redis: Login` until that token would otherwise expire (at most 15 minutes from issuance, not necessarily 15 minutes after logout) and revokes its row in `refresh_token` (`Main Database`). If the token is replayed before its expiry, `Auth` finds its ID on the blacklist and rejects the request.

2. **Separate partner and website routes with distinct authentication checks (Shared Infrastructure, A06, D21)**  
   The same backend uses `/api/v1/**` for the provider website and `/partner/v1/**` for `Customer Portal`, with separate checks so credentials for one caller cannot be used on the other's routes. Partner passes are signed, last about a minute, and carry sender, recipient, permissions, and expiry claims.
   *Concrete example:* When `Customer Portal` requests a price quote via `POST /partner/v1/bookings/quote`, Shared Infrastructure verifies the partner pass before `Booking` processes it. If a receptionist's access-token JWE is sent to that partner route, the partner check rejects it.

## Limitations

1. **Membership-tier trust (D25)**
   BOOK-00 accepts `membershipTier` from the authenticated `Customer Portal`; `Provider Portal` no longer calls MEMBER-01. The signed partner pass authenticates CP, but does not independently verify the customer's tier.
   *Concrete example:* If CP sends an incorrect membership tier with a quote request because of a bug or compromised partner credentials, PP could apply an unentitled discount.
   *Trade-off:* PP avoids a membership lookup on every quote and does not own customer accounts or a membership database. It still stores booking contact details such as customer email and phone, and payout details such as the payout email.

2. **Public endpoint on Render (D22, A17)**
   The Render deployment exposes the provider portal over HTTPS so CP can call PP and PayPal can deliver webhooks. This also makes the public endpoint reachable by internet traffic.
   *Concrete example:* A bot repeatedly submits wrong passwords for one account to `POST /api/v1/auth/login`. The documented account lockout after five failures for that account within 60 seconds is an existing control; the documentation does not establish IP-based rate limiting.
   *Trade-off:* Existing documented controls include HTTPS, signed short-lived partner passes for CP routes, and PayPal signature verification for webhook notices. IP allowlisting for `/partner/v1/**` and PayPal webhooks, and rate limiting at the edge or application, are proposed mitigations—not existing controls.
