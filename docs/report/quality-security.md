# Quality Justification: Security (M1-P03)

## Advantages

1. **Dedicated login Redis for revocation and account lockout (`Redis: Login`, `Auth` module, PP-LOGIN-M02 / PP-LOGIN-M04)**  
   Separating `Redis: Login` from `Redis: Cache` means flushing cached ratings cannot log users out or clear active lockouts. `Auth` checks the access-token blacklist on every logged-in request. Five failed login attempts for the same account within 60 seconds trigger a lockout; email and phone attempts for that account add up. The proposed lockout duration is 15 minutes, not a confirmed requirement. If login Redis is unavailable, logins and logged-in requests fail closed with `503` because the blacklist cannot be checked.
   *Concrete example:* When a receptionist logs out, `Auth` adds the access-token ID to the blacklist in `Redis: Login` until that token would otherwise expire (at most 15 minutes from issuance, not necessarily 15 minutes after logout) and revokes its row in `refresh_token` (`Main Database`). If the token is replayed before its expiry, `Auth` finds its ID on the blacklist and rejects the request.

2. **Separate partner and website routes with distinct authentication checks (Shared Infrastructure, A06, D21)**  
   The same backend uses `/api/v1/**` for the provider website and `/partner/v1/**` for `Customer Portal`, with separate checks so credentials for one caller cannot be used on the other's routes. Partner passes are signed, last about a minute, and carry sender, recipient, permissions, and expiry claims.
   *Concrete example:* When `Customer Portal` requests a price quote via `POST /partner/v1/bookings/quote`, Shared Infrastructure verifies the partner pass before `Booking` processes it. If a receptionist's access-token JWE is sent to that partner route, the partner check rejects it.

## Limitations

1. **Membership-tier trust is intended by D25, but conflicts with the API contract**  
   D25 decides to remove MEMBER-01 and have `Provider Portal` trust the membership tier supplied by the authenticated `Customer Portal`, which owns customer accounts. However, the current API contract still lists MEMBER-01, says PP verifies membership through it, and says PP must not rely solely on unverified client-provided values (`api-contract/README.md` §§5.3a, 5.11). These documents conflict, so this trust model should not be presented as settled until the contract is aligned with D25 or the decision is revised.
   *Concrete example:* Under D25's intended behavior, if CP sends an incorrect membership tier with a quote request, PP could apply an unentitled discount; a signed partner pass authenticates CP but does not independently verify the customer's tier.
   *Trade-off:* If D25 is retained, PP avoids a membership lookup on every quote and keeps no customer PII, but accepts the risk of a CP bug or compromised partner credentials. The contract discrepancy must be resolved before treating this as the implemented behavior.

2. **Publicly reachable front-door server (Caddy, D22)**  
   Deploying Caddy on a public server with HTTPS makes PayPal webhooks and CP-to-PP calls reachable, but also exposes the public endpoint to internet traffic. The system-context diagram shows Caddy load-balancing requests across both backend copies.
   *Concrete example:* A bot repeatedly submits wrong passwords for one account to `POST /api/v1/auth/login`. The documented control is an account lockout after five failures for that account within 60 seconds; the documentation does not establish IP-based rate limiting.
   *Trade-off:* A public HTTPS endpoint supports the planned deployment and PayPal webhook delivery (D22). IP allowlisting for `/partner/v1/**` and PayPal webhooks, and rate limiting at Caddy, are future proposals—not existing controls.
