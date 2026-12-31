package com.roomscanner.provider.booking;

import com.roomscanner.provider.booking.CustomerBookings.Detail;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ReceptionistWorkflow {
    /** DECLINE is for a waiting booking, CANCEL for an approved one. */
    enum Decision { APPROVE, DECLINE, CANCEL }

    enum Tab { WAITING, APPROVED, CANCELLED, PAST, ARCHIVED }

    record Row(String id, UUID branch, String branchName, String roomName, String guest,
                      LocalDate checkIn, LocalDate checkOut, int rooms, int adults, int children,
                      int paidCents, String status, boolean archived, Instant createdAt) {}
    record Entry(Row booking, Tab tab) {}

    List<Entry> list(UUID provider);
    void archive(UUID provider, String id);

    Detail get(UUID provider, String id);
    Detail decide(UUID provider, String id, Decision decision);
}
