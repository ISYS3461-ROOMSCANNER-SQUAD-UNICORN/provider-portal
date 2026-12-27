package com.roomscanner.provider.search;

import java.time.LocalDate;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.format.annotation.DateTimeFormat;

/** Query values of SEARCH-02 (contract §5.2). */
public record BranchRoomsRequest(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut,
        String cursor,
        @Min(value = 1, message = "must be between 1 and 50")
        @Max(value = 50, message = "must be between 1 and 50") Integer limit) {

    public BranchRoomsRequest {
        limit = limit == null ? 20 : limit;
    }
}
