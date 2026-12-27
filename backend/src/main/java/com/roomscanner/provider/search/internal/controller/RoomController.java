package com.roomscanner.provider.search.internal.controller;

import com.roomscanner.provider.search.BranchRoomsRequest;
import com.roomscanner.provider.search.BranchRoomsResponse;
import com.roomscanner.provider.search.RoomDetails;
import com.roomscanner.provider.search.RoomDetailsRequest;
import com.roomscanner.provider.search.SearchApi;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** SEARCH-02 and SEARCH-03: CP opens a branch, then one of its rooms (contract §5.2, §5.3). */
@RestController
@RequestMapping("/partner/v1")
class RoomController {
    private final SearchApi search;

    RoomController(SearchApi search) { this.search = search; }

    @GetMapping("/branches/{branchId}/rooms")
    BranchRoomsResponse branchRooms(@PathVariable String branchId, @Valid @ModelAttribute BranchRoomsRequest request) {
        return search.branchRooms(branchId, request);
    }

    @GetMapping("/rooms/{roomId}")
    RoomDetails roomDetails(@PathVariable String roomId, @Valid @ModelAttribute RoomDetailsRequest request) {
        return search.roomDetails(roomId, request);
    }
}
