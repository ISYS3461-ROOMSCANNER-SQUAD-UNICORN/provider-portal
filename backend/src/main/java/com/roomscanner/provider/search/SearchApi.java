package com.roomscanner.provider.search;

/** Exposed module interface for searching bookable branches and reading their rooms. */
public interface SearchApi {
    SearchProvidersResponse searchProviders(SearchProvidersRequest request);
    BranchRoomsResponse branchRooms(String branchId, BranchRoomsRequest request);
    RoomDetails roomDetails(String roomId, RoomDetailsRequest request);
}
