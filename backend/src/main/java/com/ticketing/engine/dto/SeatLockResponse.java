package com.ticketing.engine.dto;

import com.ticketing.engine.model.SeatStatus;

public record SeatLockResponse(
    Long seatId,
    Long eventId,
    String seatNumber,
    SeatStatus status,
    long ttlSeconds,
    Long lockedByUserId
) {
}
