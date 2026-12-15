package com.ticketing.engine.dto;

import com.ticketing.engine.model.Role;

public record AuthResponse(
    String token,
    Long userId,
    String name,
    String email,
    Role role
) {
}
