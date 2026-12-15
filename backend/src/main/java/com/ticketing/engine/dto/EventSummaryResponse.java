package com.ticketing.engine.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record EventSummaryResponse(
    Long id,
    String title,
    String venue,
    Instant eventDate,
    Integer totalSeats,
    Long availableSeats,
    Long lockedSeats,
    Long bookedSeats,
    BigDecimal ticketPrice,
    Instant saleStartTime
) {
}
