package com.ticketing.engine.service;

import com.ticketing.engine.dto.BookingResponse;
import com.ticketing.engine.exception.BadRequestException;
import com.ticketing.engine.exception.ConflictException;
import com.ticketing.engine.model.Booking;
import com.ticketing.engine.model.Event;
import com.ticketing.engine.repository.BookingRepository;
import com.ticketing.engine.repository.EventRepository;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
public class BookingService {

    private final BookingRepository bookingRepository;
    private final EventRepository eventRepository;
    private final SeatLockProvider seatLockProvider;
    private final BookingTransactionService bookingTransactionService;

    public BookingService(
        BookingRepository bookingRepository,
        EventRepository eventRepository,
        SeatLockProvider seatLockProvider,
        BookingTransactionService bookingTransactionService
    ) {
        this.bookingRepository = bookingRepository;
        this.eventRepository = eventRepository;
        this.seatLockProvider = seatLockProvider;
        this.bookingTransactionService = bookingTransactionService;
    }

    public BookingResponse checkout(Long userId, Long seatId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BadRequestException("Idempotency-Key header must not be blank");
        }
        String normalizedKey = idempotencyKey.trim();

        Optional<Booking> existingOpt = bookingRepository.findByIdempotencyKey(normalizedKey);
        if (existingOpt.isPresent()) {
            return resolveIdempotentBooking(existingOpt.get(), userId, seatId);
        }

        Optional<SeatLockProvider.SeatLockInfo> lockInfo = seatLockProvider.getLockInfo(seatId);
        if (lockInfo.isEmpty() || !lockInfo.get().ownerUserId().equals(userId)) {
            throw new ConflictException(
                "You do not hold an active lock for this seat. Please select and lock the seat again."
            );
        }

        Booking savedBooking;
        try {
            savedBooking = bookingTransactionService.confirmBookingInTransaction(userId, seatId, normalizedKey);
        } catch (DataIntegrityViolationException ex) {
            Optional<Booking> raceReplay = bookingRepository.findByIdempotencyKey(normalizedKey);
            if (raceReplay.isPresent()) {
                return resolveIdempotentBooking(raceReplay.get(), userId, seatId);
            }
            throw ex;
        }

        seatLockProvider.releaseLockIfOwned(seatId, userId);

        Event event = eventRepository.findById(savedBooking.getEventId()).orElse(null);
        return toBookingResponse(savedBooking, event);
    }

    public List<BookingResponse> getUserBookings(Long userId) {
        List<Booking> bookings = bookingRepository.findByUserIdOrderByCreatedAtDesc(userId);
        if (bookings.isEmpty()) {
            return List.of();
        }
        List<Long> eventIds = bookings.stream().map(Booking::getEventId).distinct().toList();
        Map<Long, Event> eventMap = eventRepository.findAllById(eventIds).stream()
            .collect(Collectors.toMap(Event::getId, Function.identity()));

        return bookings.stream()
            .map(booking -> toBookingResponse(booking, eventMap.get(booking.getEventId())))
            .toList();
    }

    private BookingResponse resolveIdempotentBooking(Booking existing, Long userId, Long seatId) {
        if (!existing.getUserId().equals(userId) || !existing.getSeatId().equals(seatId)) {
            throw new ConflictException("Idempotency-Key has already been used for a different booking request");
        }
        Event event = eventRepository.findById(existing.getEventId()).orElse(null);
        return toBookingResponse(existing, event);
    }

    private BookingResponse toBookingResponse(Booking booking, Event event) {
        return new BookingResponse(
            booking.getId(),
            booking.getUserId(),
            booking.getEventId(),
            event != null ? event.getTitle() : "Event #" + booking.getEventId(),
            event != null ? event.getVenue() : "Main Venue",
            event != null ? event.getEventDate() : null,
            booking.getSeatId(),
            booking.getSeatNumber(),
            booking.getIdempotencyKey(),
            booking.getStatus(),
            booking.getTotalAmount(),
            booking.getCreatedAt()
        );
    }
}
