package com.roomscanner.provider.booking;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** CP must authenticate the customer before passing their ID to the partner API. */
public interface CustomerBookings {
    Optional<Detail> find(String customerId, String bookingId);
    Page list(String customerId, UUID providerId, String cursor, int limit);

    record Page(List<Detail> bookings, String nextCursor) {}

    record Detail(@JsonUnwrapped Snapshot booking, String city, String propertyTimeZone) {}

    record Money(BigDecimal amount, String currency) {
        public static Money usd(int cents) {
            return new Money(BigDecimal.valueOf(cents, 2), "USD");
        }
    }

    record Snapshot(
            String bookingId, String quoteId, String customerId, UUID providerId, String providerName,
            UUID branchId, String branchName, String branchAddress, String countryCode,
            UUID roomId, String roomName, LocalDate checkIn, LocalDate checkOut,
            int roomQuantity, int adults, int children, String membershipTier,
            Money totalPaid, Money discount, UUID discountPolicyId,
            String customerEmail, String customerPhone, String customerCountryOfResidence,
            String paymentReference, String payerOrderId, String bookingStatus, String paymentStatus,
            String cancelledBy, String returnPayoutStatus, String returnPayoutReference, String failureCause,
            Instant createdAt, Instant updatedAt, int version) {}

    class InvalidCursor extends RuntimeException {}
    class LocationUnavailable extends RuntimeException {}
}
