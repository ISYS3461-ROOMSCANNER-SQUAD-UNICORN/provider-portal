package com.roomscanner.provider.booking.internal.service;

import com.roomscanner.provider.booking.QuoteApi.Rejected;

record QuotePrice(int subtotal, int discount, int total) {
    static QuotePrice calculate(int nightlyCents, int nights, int rooms, int percent) {
        try {
            int subtotal = Math.multiplyExact(Math.multiplyExact(nightlyCents, nights), rooms);
            // Round once over the entire stay. All operands are non-negative cents.
            int discount = (int) (((long) subtotal * percent + 50) / 100);
            return new QuotePrice(subtotal, discount, subtotal - discount);
        } catch (ArithmeticException overflow) {
            throw new Rejected(400, "VALIDATION_FAILED", "The stay exceeds the supported price range.");
        }
    }
}
