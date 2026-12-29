package com.roomscanner.provider.booking.internal.service;

import com.roomscanner.provider.booking.QuoteApi;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.booking.internal.repository.QuoteStore;
import com.roomscanner.provider.payment.QuotePayee;
import com.roomscanner.provider.property.QuoteInventory;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;

@Service
class QuoteService implements QuoteApi {
    private final QuoteInventory inventory;
    private final QuotePayee payee;
    private final BookingShardRouter shards;
    private final QuoteStore store;

    QuoteService(QuoteInventory inventory, QuotePayee payee, BookingShardRouter shards, QuoteStore store) {
        this.inventory = inventory;
        this.payee = payee;
        this.shards = shards;
        this.store = store;
    }

    @Override
    public Quote create(Request r) {
        long nights = ChronoUnit.DAYS.between(r.checkIn(), r.checkOut());
        if (nights <= 0 || nights > Integer.MAX_VALUE) {
            throw new Rejected(400, "VALIDATION_FAILED", "Check-out must follow check-in within a valid stay.");
        }
        if (r.roomQuantity() > (long) r.adults() + r.children()) {
            throw new Rejected(422, "QUANTITY_EXCEEDS_GUESTS", "Room quantity exceeds the number of guests.");
        }

        String country = inventory.find(r.roomId()).orElseThrow(QuoteService::unavailable).country();
        var shard = shards.forBranchCountry(country);
        return shard.write(db -> {
            store.lock(db, r.roomId());
            var room = inventory.find(r.roomId()).filter(item -> country.equals(item.country()))
                    .orElseThrow(QuoteService::unavailable);
            String merchant = payee.merchantId(room.provider()).orElseThrow(QuoteService::unavailable);
            // Pre-payment only. A captured payment follows BOOK-01's expired-hold recovery rules.
            if (r.quoteId() != null) return store.revalidate(db, r, merchant);
            if (!store.fits(db, r, room.quantity())) throw unavailable();

            // C2.5 will supply the discount policy. Both membership tiers currently pay list price.
            var price = QuotePrice.calculate(room.nightlyCents(), (int) nights, r.roomQuantity(), 0);
            String id = shard.newId();
            var expires = store.replace(db, r, room, id, price.subtotal(), price.discount());
            return new Quote(id, expires, (int) nights, Money.usd(price.subtotal()), Money.usd(price.discount()),
                    Money.usd(price.total()), null, merchant);
        });
    }

    private static Rejected unavailable() {
        return new Rejected(409, "ROOM_NOT_AVAILABLE", "The room is unavailable for the requested stay.");
    }
}
