package com.ticketing.engine.service;

import com.ticketing.engine.dto.CreateEventRequest;
import com.ticketing.engine.dto.EventSeatsResponse;
import com.ticketing.engine.dto.EventSummaryResponse;
import com.ticketing.engine.dto.SeatStatusResponse;
import com.ticketing.engine.exception.ResourceNotFoundException;
import com.ticketing.engine.model.Event;
import com.ticketing.engine.model.Seat;
import com.ticketing.engine.model.SeatStatus;
import com.ticketing.engine.repository.EventRepository;
import com.ticketing.engine.repository.SeatRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EventService {

    private static final int SEATS_PER_ROW = 10;

    private final EventRepository eventRepository;
    private final SeatRepository seatRepository;
    private final SeatLockProvider seatLockProvider;

    public EventService(
        EventRepository eventRepository,
        SeatRepository seatRepository,
        SeatLockProvider seatLockProvider
    ) {
        this.eventRepository = eventRepository;
        this.seatRepository = seatRepository;
        this.seatLockProvider = seatLockProvider;
    }

    @Transactional
    public EventSummaryResponse createEvent(CreateEventRequest request) {
        Event event = new Event(
            request.title().trim(),
            request.venue().trim(),
            request.eventDate(),
            request.totalSeats(),
            request.ticketPrice(),
            request.saleStartTime()
        );
        Event savedEvent = eventRepository.save(event);

        List<Seat> seats = new ArrayList<>(request.totalSeats());
        for (int i = 0; i < request.totalSeats(); i++) {
            char rowLetter = (char) ('A' + (i / SEATS_PER_ROW));
            int columnNumber = (i % SEATS_PER_ROW) + 1;
            String seatNumber = rowLetter + String.valueOf(columnNumber);
            seats.add(new Seat(savedEvent.getId(), seatNumber, SeatStatus.AVAILABLE));
        }
        seatRepository.saveAll(seats);

        return new EventSummaryResponse(
            savedEvent.getId(),
            savedEvent.getTitle(),
            savedEvent.getVenue(),
            savedEvent.getEventDate(),
            savedEvent.getTotalSeats(),
            (long) savedEvent.getTotalSeats(),
            0L,
            0L,
            savedEvent.getTicketPrice(),
            savedEvent.getSaleStartTime()
        );
    }

    public List<EventSummaryResponse> getAllEvents() {
        List<Event> events = eventRepository.findAllByOrderBySaleStartTimeAsc();
        return events.stream()
            .map(event -> {
                List<Seat> seats = seatRepository.findByEventIdOrderByIdAsc(event.getId());
                return buildEventSummary(event, seats, fetchLockMap(seats));
            })
            .toList();
    }

    public EventSeatsResponse getEventWithSeats(Long eventId, Long currentUserId) {
        Event event = eventRepository.findById(eventId)
            .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + eventId));

        List<Seat> seats = seatRepository.findByEventIdOrderByIdAsc(eventId);
        Map<Long, SeatLockProvider.SeatLockInfo> lockMap = fetchLockMap(seats);

        List<SeatStatusResponse> seatResponses = seats.stream()
            .map(seat -> toSeatStatusResponse(seat, lockMap.get(seat.getId()), currentUserId))
            .toList();

        EventSummaryResponse summary = buildEventSummary(event, seats, lockMap);
        return new EventSeatsResponse(summary, seatResponses);
    }

    private Map<Long, SeatLockProvider.SeatLockInfo> fetchLockMap(List<Seat> seats) {
        List<Long> nonBookedSeatIds = seats.stream()
            .filter(seat -> seat.getStatus() != SeatStatus.BOOKED)
            .map(Seat::getId)
            .toList();
        return seatLockProvider.getLockInfoBatch(nonBookedSeatIds);
    }

    private EventSummaryResponse buildEventSummary(
        Event event,
        List<Seat> seats,
        Map<Long, SeatLockProvider.SeatLockInfo> lockMap
    ) {
        long booked = 0;
        long locked = 0;
        long available = 0;

        for (Seat seat : seats) {
            if (seat.getStatus() == SeatStatus.BOOKED) {
                booked++;
            } else if (lockMap.containsKey(seat.getId())) {
                locked++;
            } else {
                available++;
            }
        }

        return new EventSummaryResponse(
            event.getId(),
            event.getTitle(),
            event.getVenue(),
            event.getEventDate(),
            event.getTotalSeats(),
            available,
            locked,
            booked,
            event.getTicketPrice(),
            event.getSaleStartTime()
        );
    }

    private SeatStatusResponse toSeatStatusResponse(
        Seat seat,
        SeatLockProvider.SeatLockInfo lockInfo,
        Long currentUserId
    ) {
        if (seat.getStatus() == SeatStatus.BOOKED) {
            return new SeatStatusResponse(
                seat.getId(),
                seat.getEventId(),
                seat.getSeatNumber(),
                SeatStatus.BOOKED,
                0L,
                false
            );
        }
        if (lockInfo != null) {
            boolean mine = currentUserId != null && currentUserId.equals(lockInfo.ownerUserId());
            return new SeatStatusResponse(
                seat.getId(),
                seat.getEventId(),
                seat.getSeatNumber(),
                SeatStatus.LOCKED,
                lockInfo.remainingSeconds(),
                mine
            );
        }
        return new SeatStatusResponse(
            seat.getId(),
            seat.getEventId(),
            seat.getSeatNumber(),
            SeatStatus.AVAILABLE,
            0L,
            false
        );
    }
}
