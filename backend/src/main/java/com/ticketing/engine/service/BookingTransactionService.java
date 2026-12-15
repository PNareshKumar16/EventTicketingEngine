package com.ticketing.engine.service;

import com.ticketing.engine.exception.ConflictException;
import com.ticketing.engine.exception.ResourceNotFoundException;
import com.ticketing.engine.model.Booking;
import com.ticketing.engine.model.BookingStatus;
import com.ticketing.engine.model.Event;
import com.ticketing.engine.model.Seat;
import com.ticketing.engine.model.SeatStatus;
import com.ticketing.engine.repository.BookingRepository;
import com.ticketing.engine.repository.EventRepository;
import com.ticketing.engine.repository.SeatRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingTransactionService {

    private final SeatRepository seatRepository;
    private final EventRepository eventRepository;
    private final BookingRepository bookingRepository;

    public BookingTransactionService(
        SeatRepository seatRepository,
        EventRepository eventRepository,
        BookingRepository bookingRepository
    ) {
        this.seatRepository = seatRepository;
        this.eventRepository = eventRepository;
        this.bookingRepository = bookingRepository;
    }

    @Transactional
    public Booking confirmBookingInTransaction(Long userId, Long seatId, String idempotencyKey) {
        Seat seat = seatRepository.findById(seatId)
            .orElseThrow(() -> new ResourceNotFoundException("Seat not found with id: " + seatId));

        if (seat.getStatus() == SeatStatus.BOOKED) {
            throw new ConflictException("Seat " + seat.getSeatNumber() + " is already booked");
        }

        Event event = eventRepository.findById(seat.getEventId())
            .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + seat.getEventId()));

        seat.setStatus(SeatStatus.BOOKED);
        seatRepository.saveAndFlush(seat);

        Booking booking = new Booking(
            userId,
            event.getId(),
            seat.getId(),
            seat.getSeatNumber(),
            idempotencyKey,
            BookingStatus.CONFIRMED,
            event.getTicketPrice(),
            Instant.now()
        );
        return bookingRepository.saveAndFlush(booking);
    }
}
