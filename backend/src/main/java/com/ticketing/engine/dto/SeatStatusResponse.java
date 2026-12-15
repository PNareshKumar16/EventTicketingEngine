package com.ticketing.engine.dto;

import com.ticketing.engine.model.SeatStatus;

public record SeatStatusResponse(
    Long id,
    Long eventId,
    String seatNumber,
    SeatStatus status,
    Long lockRemainingSeconds,
    boolean lockedByCurrentUser
) {
}
