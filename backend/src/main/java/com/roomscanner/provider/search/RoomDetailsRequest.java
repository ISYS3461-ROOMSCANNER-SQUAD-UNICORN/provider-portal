package com.roomscanner.provider.search;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/** Query values of SEARCH-03 (contract §5.3). */
public record RoomDetailsRequest(
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkIn,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate checkOut) {}
