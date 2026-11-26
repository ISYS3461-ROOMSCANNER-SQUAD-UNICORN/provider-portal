# PP's Final Proposal to the Customer Portal Team

**From:** Provider Portal (PP) team
**To:** Customer Portal (CP) team
**Date:** 26 Nov 2026
**Reply by:** Fri 28 Nov 2026, 6 pm

---

## Summary

Thanks for the v0.3 proposals. We've gone through every point in the contract. Below is PP's final proposal. It accepts most of your v0.3 additions and settles everything the contract left open.

Please build your side to this from now on. The full details will be in **API contract v0.4**, which we'll publish by Sun 30 Nov.

## Changing Something

We're open to changes. Since we've made the first full proposal, it's up to you to raise anything you need. If a point doesn't work for you, by **Fri 28 Nov, 6 pm** please:

1. send us the point, why it doesn't work, and what you'd like instead; and
2. suggest a time to meet so we can settle it.

Anything not raised by then is treated as agreed. Until a change is agreed, both teams build to this version.

## Your v0.3 Proposals We Accept

- PayPal (test mode), plus a customer payout email on the booking
- Price quote before payment, holding the rooms for 15 minutes
- Held rooms don't count as available
- Filters: "any of" within one group, "all of" across groups
- Ratings for many providers in one request (RATING-02)
- Booking list for a customer (BOOK-05)
- Customer contact fields on the booking
- Event suggestions: PP runs the live connection, the request ID is copied into each message, and we send 0–2 providers, with unrated providers last
- Room details include description, branch address and city
- Customers can cancel only before the check-in date

## Where Our Proposal Differs From Your v0.3

1. **Review comments are not part of PP's search results.** You already hold them, so show them from your side. Sending them CP → PP → CP adds a slow extra step.
2. **REVIEW-01 is removed.** Check whether a customer may review using the booking list.
3. **MEMBER-01 is removed.** Send the customer's membership tier with the quote request. PP trusts it because your request carries your signed pass.
4. **PP keeps the only copy of bookings.** Ask PP when you need them, rather than keeping your own copy.
5. **One booking format** is used for create, view, list and update notices.
6. **Top-two tie-break:** highest rating, then more reviews, then the provider that joined first.

## The Full Proposal

### Money and booking

- USA and Canada only. All prices in US dollars, with cents.
- CP gets a quote from PP before payment. The quote gives the total, with the discount already applied, a quote number, and the provider's PayPal account to pay. CP charges exactly that total, then sends the booking with the quote number.
- Discounts are percentages only and are fixed when the quote is made. The separate discount request (DISCOUNT-01) is no longer needed.
- If the room is gone after the customer has paid, PP returns the money automatically and replies "room not available" with the payout reference.
- Cancelling: the customer always gets the full amount back. Customers can cancel until the day before check-in; receptionists can cancel any time before check-in. Every booking records who cancelled.
- Send a unique request ID with each booking. If the same booking arrives twice, you get the original back, not a second booking.

### Search and ratings

- Amenities, bed types and provider types use fixed codes listed in the contract. You choose the labels you show.
- Results come 20 at a time, with a "next page" token.
- Ratings come from you. PP keeps each answer for 10 minutes.

### Connecting our systems

- Every request carries a short-lived signed pass saying who sent it, who it's for, what it allows and when it expires.
- Both portals run on public servers with real web addresses and free trusted HTTPS certificates.
- PP tells you when a booking is approved or cancelled (a receptionist turning down a pending booking counts as a cancellation), and when the money-back payout succeeds or fails, with the reason if it fails. If you're down, PP retries for a while. Each notice has a unique ID so you can ignore repeats.
- Event suggestions: you send the event and city as a normal request. PP replies "accepted", then sends the top two over the live connection. You connect with your pass.
- Every error reply uses a fixed error name from the contract.
- Check-in and check-out are plain dates in the property's local time.

### Still being finalised by Fri 28 Nov (we'll send these separately)

- how branches show in search results;
- how rating percentages are worked out. Your suggestion is on the table.

## More Detail

- Point-by-point comparison with contract v0.3: [api-contract-conflicts.md](api-contract-conflicts.md)
- Our reasons for each decision: [decisions.md](decisions.md)
