package com.ticketing.engine.dto;

import java.util.List;

public record EventSeatsResponse(
    EventSummaryResponse event,
    List<SeatStatusResponse> seats
) {
}
