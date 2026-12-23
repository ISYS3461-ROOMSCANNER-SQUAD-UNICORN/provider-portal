package com.roomscanner.provider.booking.internal.service;

import com.roomscanner.provider.booking.CustomerBookings;
import com.roomscanner.provider.booking.internal.repository.BookingDatabase;
import com.roomscanner.provider.booking.internal.repository.BookingShardRouter;
import com.roomscanner.provider.booking.internal.repository.CustomerBookingStore;
import com.roomscanner.provider.booking.internal.repository.CustomerBookingStore.Position;
import com.roomscanner.provider.property.BranchLocations;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

@Service
class CustomerBookingService implements CustomerBookings {
    private static final Comparator<Snapshot> NEWEST = Comparator.comparing(Snapshot::createdAt)
            .thenComparing(Snapshot::bookingId).reversed();
    private final BookingShardRouter shards;
    private final CustomerBookingStore store;
    private final BranchLocations locations;

    CustomerBookingService(BookingShardRouter shards, CustomerBookingStore store, BranchLocations locations) {
        this.shards = shards;
        this.store = store;
        this.locations = locations;
    }

    @Override
    public Optional<Detail> find(String customerId, String bookingId) {
        BookingDatabase shard;
        try {
            shard = shards.forId(bookingId);
        } catch (IllegalArgumentException invalidId) {
            return Optional.empty();
        }
        return shard.read(db -> store.find(db, customerId, bookingId))
                .map(snapshot -> details(List.of(snapshot)).getFirst());
    }

    @Override
    public Page list(String customerId, UUID providerId, String cursor, int limit) {
        Position after = cursor == null ? null : position(customerId, providerId, cursor);
        // Both shards seek past the last row actually returned, including ties.
        var rows = Stream.of("US", "CA")
                .flatMap(country -> shards.forBranchCountry(country)
                        .read(db -> store.page(db, customerId, providerId, after, limit)).stream())
                .sorted(NEWEST).toList();
        var visible = rows.subList(0, Math.min(rows.size(), limit));
        String next = rows.size() > limit ? encode(providerId, visible.getLast().bookingId()) : null;
        return new Page(details(visible), next);
    }

    private List<Detail> details(List<Snapshot> rows) {
        var branches = rows.stream().map(Snapshot::branchId).collect(Collectors.toSet());
        var byBranch = locations.findAll(branches);
        return rows.stream().map(row -> {
            var location = byBranch.get(row.branchId());
            if (location == null) throw new LocationUnavailable();
            return new Detail(row, location.city(), location.timeZone());
        }).toList();
    }

    private String encode(UUID providerId, String id) {
        String key = (providerId == null ? "" : providerId.toString()) + ":" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(key.getBytes(StandardCharsets.US_ASCII));
    }

    private Position position(String customer, UUID provider, String cursor) {
        if (cursor.length() > 128) throw new InvalidCursor();
        try {
            String key = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.US_ASCII);
            String id = key.substring(key.indexOf(':') + 1);
            if (!encode(provider, id).equals(cursor)) throw new InvalidCursor();
            // Never trust the cursor to supply the owner or sort key.
            return shards.forId(id).read(db -> store.position(db, customer, id, provider))
                    .orElseThrow(InvalidCursor::new);
        } catch (IllegalArgumentException invalid) {
            throw new InvalidCursor();
        }
    }
}
