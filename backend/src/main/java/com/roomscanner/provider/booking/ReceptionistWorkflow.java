package com.roomscanner.provider.booking;

import com.roomscanner.provider.booking.CustomerBookings.Detail;
import java.util.UUID;

public interface ReceptionistWorkflow {
    enum Decision { APPROVE, DECLINE }

    Detail get(UUID provider, String id);
    Detail decide(UUID provider, String id, Decision decision);
}
