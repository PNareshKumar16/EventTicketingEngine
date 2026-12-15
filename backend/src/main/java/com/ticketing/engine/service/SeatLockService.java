package com.ticketing.engine.service;

import com.ticketing.engine.dto.SeatLockResponse;
import com.ticketing.engine.exception.ConflictException;
import com.ticketing.engine.exception.ForbiddenException;
import com.ticketing.engine.exception.ResourceNotFoundException;
import com.ticketing.engine.model.Event;
import com.ticketing.engine.model.Seat;
import com.ticketing.engine.model.SeatStatus;
import com.ticketing.engine.repository.EventRepository;
import com.ticketing.engine.repository.SeatRepository;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class SeatLockService {

    private final SeatRepository seatRepository;
    private final EventRepository eventRepository;
    private final SeatLockProvider seatLockProvider;
    private final long lockTtlSeconds;

    public SeatLockService(
        SeatRepository seatRepository,
        EventRepository eventRepository,
        SeatLockProvider seatLockProvider,
        @Value("${app.lock.ttl-seconds:600}") long lockTtlSeconds
    ) {
        this.seatRepository = seatRepository;
        this.eventRepository = eventRepository;
        this.seatLockProvider = seatLockProvider;
        this.lockTtlSeconds = lockTtlSeconds;
    }

    public SeatLockResponse lockSeat(Long seatId, Long userId) {
        Seat seat = seatRepository.findById(seatId)
            .orElseThrow(() -> new ResourceNotFoundException("Seat not found with id: " + seatId));

        Event event = eventRepository.findById(seat.getEventId())
            .orElseThrow(() -> new ResourceNotFoundException("Event not found with id: " + seat.getEventId()));

        if (event.getSaleStartTime().isAfter(Instant.now())) {
            throw new ConflictException("Flash sale for this event has not started yet");
        }

        if (seat.getStatus() == SeatStatus.BOOKED) {
            throw new ConflictException("Seat " + seat.getSeatNumber() + " is already booked");
        }

        boolean acquired = seatLockProvider.tryAcquireLock(seatId, userId, lockTtlSeconds);
        if (!acquired) {
            Optional<SeatLockProvider.SeatLockInfo> existingLock = seatLockProvider.getLockInfo(seatId);
            if (existingLock.isPresent() && existingLock.get().ownerUserId().equals(userId)) {
                return new SeatLockResponse(
                    seat.getId(),
                    seat.getEventId(),
                    seat.getSeatNumber(),
                    SeatStatus.LOCKED,
                    existingLock.get().remainingSeconds(),
                    userId
                );
            }
            throw new ConflictException("Seat " + seat.getSeatNumber() + " is currently locked by another user");
        }

        // Re-check DB status after lock acquisition to close the TOCTOU window with concurrent checkouts.
        Seat freshSeat = seatRepository.findById(seatId)
            .orElseThrow(() -> new ResourceNotFoundException("Seat not found with id: " + seatId));
        if (freshSeat.getStatus() == SeatStatus.BOOKED) {
            seatLockProvider.releaseLockIfOwned(seatId, userId);
            throw new ConflictException("Seat " + freshSeat.getSeatNumber() + " is already booked");
        }

        return new SeatLockResponse(
            freshSeat.getId(),
            freshSeat.getEventId(),
            freshSeat.getSeatNumber(),
            SeatStatus.LOCKED,
            lockTtlSeconds,
            userId
        );
    }

    public void unlockSeat(Long seatId, Long userId, boolean isAdmin) {
        if (!seatRepository.existsById(seatId)) {
            throw new ResourceNotFoundException("Seat not found with id: " + seatId);
        }

        Optional<SeatLockProvider.SeatLockInfo> lockInfo = seatLockProvider.getLockInfo(seatId);
        if (lockInfo.isEmpty()) {
            return;
        }

        if (!isAdmin && !lockInfo.get().ownerUserId().equals(userId)) {
            throw new ForbiddenException("You do not hold the lock for this seat");
        }

        if (isAdmin) {
            seatLockProvider.forceReleaseLock(seatId);
        } else {
            seatLockProvider.releaseLockIfOwned(seatId, userId);
        }
    }
}
