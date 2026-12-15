package com.ticketing.engine.controller;

import com.ticketing.engine.dto.SeatLockResponse;
import com.ticketing.engine.model.Role;
import com.ticketing.engine.security.UserPrincipal;
import com.ticketing.engine.service.SeatLockService;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/seats")
public class SeatLockController {

    private final SeatLockService seatLockService;

    public SeatLockController(SeatLockService seatLockService) {
        this.seatLockService = seatLockService;
    }

    @PostMapping("/{seatId}/lock")
    public ResponseEntity<SeatLockResponse> lockSeat(
        @PathVariable Long seatId,
        @AuthenticationPrincipal UserPrincipal principal
    ) {
        return ResponseEntity.ok(seatLockService.lockSeat(seatId, principal.getId()));
    }

    @DeleteMapping("/{seatId}/lock")
    public ResponseEntity<Map<String, Object>> unlockSeat(
        @PathVariable Long seatId,
        @AuthenticationPrincipal UserPrincipal principal
    ) {
        boolean isAdmin = principal.getRole() == Role.ROLE_ADMIN;
        seatLockService.unlockSeat(seatId, principal.getId(), isAdmin);
        return ResponseEntity.ok(Map.of(
            "released", true,
            "seatId", seatId
        ));
    }
}
