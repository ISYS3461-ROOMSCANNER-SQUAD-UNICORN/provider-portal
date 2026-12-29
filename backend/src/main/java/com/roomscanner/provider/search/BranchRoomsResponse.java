package com.roomscanner.provider.search;

import java.util.List;

/** One page of a branch's rooms. nextCursor is null on the last page. */
public record BranchRoomsResponse(List<RoomSummary> rooms, String nextCursor) {}
