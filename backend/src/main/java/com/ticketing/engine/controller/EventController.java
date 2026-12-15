package com.ticketing.engine.controller;

import com.ticketing.engine.dto.EventSeatsResponse;
import com.ticketing.engine.dto.EventSummaryResponse;
import com.ticketing.engine.security.UserPrincipal;
import com.ticketing.engine.service.EventService;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping
    public ResponseEntity<List<EventSummaryResponse>> getAllEvents() {
        return ResponseEntity.ok(eventService.getAllEvents());
    }

    @GetMapping("/{eventId}/seats")
    public ResponseEntity<EventSeatsResponse> getEventSeats(
        @PathVariable Long eventId,
        @AuthenticationPrincipal UserPrincipal principal
    ) {
        Long currentUserId = principal != null ? principal.getId() : null;
        return ResponseEntity.ok(eventService.getEventWithSeats(eventId, currentUserId));
    }
}
