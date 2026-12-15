package com.ticketing.engine.dto;

import com.ticketing.engine.model.BookingStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record BookingResponse(
    Long id,
    Long userId,
    Long eventId,
    String eventTitle,
    String venue,
    Instant eventDate,
    Long seatId,
    String seatNumber,
    String idempotencyKey,
    BookingStatus status,
    BigDecimal totalAmount,
    Instant createdAt
) {
}
