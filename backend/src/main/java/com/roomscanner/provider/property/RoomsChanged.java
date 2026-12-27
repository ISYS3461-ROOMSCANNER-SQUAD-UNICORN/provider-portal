package com.roomscanner.provider.property;

import java.util.UUID;

/**
 * Something CP can see in search changed at this branch: a room, its price, its bookings or the branch itself.
 * Publish it inside the transaction that saves the change; Search clears its copies after the commit (D28).
 */
public record RoomsChanged(UUID branchId) {}
