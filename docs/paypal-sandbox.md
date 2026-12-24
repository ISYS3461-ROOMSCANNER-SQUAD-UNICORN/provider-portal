# PayPal sandbox accounts (#145)

Test accounts under Duc Anh's PayPal developer login (developer.paypal.com, Sandbox mode).
No real money. Passwords and app keys are never written here: see each account's
**⋮ → View/edit account** on the dashboard. App keys live only in the local `.env`.

| Plays | Sandbox account | Type | Country |
|---|---|---|---|
| Hotel (gets paid, merchant ID J7CSXX8VV894W) | roomscanner-hotel@business.example.com | Business | US |
| CP (runs the checkout, our stand-in) | roomscanner-cp@business.example.com | Business | US |
| Buyer (guest who pays) | roomscanner-buyer@personal.example.com | Personal | US |

The two default accounts (country VN) are not used.

## Apps

| App | Linked to | Keys in `.env` |
|---|---|---|
| `hotel` | Hotel account | `PAYPAL_HOTEL_CLIENT_ID`, `PAYPAL_HOTEL_SECRET` |
| `cp` | CP account | `PAYPAL_CP_CLIENT_ID`, `PAYPAL_CP_SECRET` |

## Why we have a CP account

In the real system CP has its own PayPal account and keys, and PP never sees them.
Ours only stands in for CP so we can test, before CP is ready, that the hotel's keys
can read a payment made by someone else's app. In the joint test with CP (D8) we use
CP's real sandbox app instead.

## Who needs the keys

Most of the team doesn't. The app never reads PayPal keys from `.env`: each hotel types
its own keys into the portal (C5.1), and PP saves them. Only these need a key pair:

- **Duc Anh (S5):** payment check, refunds, payouts.
- **Huy (C5.1, save and check PayPal keys):** paste the `hotel` app's keys into the portal to test.

Ask Duc Anh for them in a private message. The repository is public, so keys never go in
git, `.env.example` or the team chat.
