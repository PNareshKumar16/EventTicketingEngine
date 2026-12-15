package com.ticketing.engine.dto;

import jakarta.validation.constraints.NotNull;

public record CheckoutRequest(
    @NotNull(message = "seatId is required")
    Long seatId
) {
}
