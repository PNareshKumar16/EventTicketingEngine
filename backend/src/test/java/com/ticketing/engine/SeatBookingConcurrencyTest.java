package com.ticketing.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ticketing.engine.dto.BookingResponse;
import com.ticketing.engine.dto.CreateEventRequest;
import com.ticketing.engine.dto.EventSeatsResponse;
import com.ticketing.engine.dto.EventSummaryResponse;
import com.ticketing.engine.exception.ConflictException;
import com.ticketing.engine.model.BookingStatus;
import com.ticketing.engine.model.Seat;
import com.ticketing.engine.model.SeatStatus;
import com.ticketing.engine.repository.BookingRepository;
import com.ticketing.engine.repository.EventRepository;
import com.ticketing.engine.repository.SeatRepository;
import com.ticketing.engine.service.BookingService;
import com.ticketing.engine.service.EventService;
import com.ticketing.engine.service.InMemorySeatLockProvider;
import com.ticketing.engine.service.SeatLockService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class SeatBookingConcurrencyTest {

    @Autowired
    private EventService eventService;

    @Autowired
    private SeatLockService seatLockService;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private InMemorySeatLockProvider lockProvider;

    private Long targetSeatId;
    private Long eventId;

    @BeforeEach
    void setUp() {
        bookingRepository.deleteAll();
        seatRepository.deleteAll();
        eventRepository.deleteAll();
        lockProvider.clearAll();

        Instant now = Instant.now();
        EventSummaryResponse event = eventService.createEvent(new CreateEventRequest(
            "Flash Sale Concurrency Test Concert",
            "Test Arena",
            now.plus(7, ChronoUnit.DAYS),
            10,
            new BigDecimal("99.00"),
            now.minus(1, ChronoUnit.MINUTES)
        ));
        this.eventId = event.id();

        EventSeatsResponse seatsResponse = eventService.getEventWithSeats(event.id(), null);
        this.targetSeatId = seatsResponse.seats().get(0).id();
    }

    @Test
    void twentyParallelThreadsCompetingForSameSeat_onlyOneSucceeds() throws Exception {
        int threadCount = 20;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger conflictCount = new AtomicInteger(0);
        List<Future<Throwable>> futures = new ArrayList<>();

        for (int i = 1; i <= threadCount; i++) {
            final long userId = i;
            futures.add(executor.submit(() -> {
                readyLatch.countDown();
                startLatch.await();
                try {
                    seatLockService.lockSeat(targetSeatId, userId);
                    bookingService.checkout(userId, targetSeatId, UUID.randomUUID().toString());
                    successCount.incrementAndGet();
                    return null;
                } catch (ConflictException ex) {
                    conflictCount.incrementAndGet();
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            }));
        }

        assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
        startLatch.countDown();

        for (Future<Throwable> future : futures) {
            Throwable unexpected = future.get(15, TimeUnit.SECONDS);
            assertThat(unexpected).isNull();
        }
        executor.shutdown();
        assertThat(executor.awaitTermination(5, TimeUnit.SECONDS)).isTrue();

        assertThat(successCount.get()).isEqualTo(1);
        assertThat(conflictCount.get()).isEqualTo(threadCount - 1);
        assertThat(bookingRepository.count()).isEqualTo(1);

        Seat seatAfter = seatRepository.findById(targetSeatId).orElseThrow();
        assertThat(seatAfter.getStatus()).isEqualTo(SeatStatus.BOOKED);
        assertThat(lockProvider.getLockInfo(targetSeatId)).isEmpty();
    }

    @Test
    void idempotentCheckoutRetry_returnsSameConfirmedBookingWithoutDuplicate() {
        long userId = 42L;
        String idempotencyKey = UUID.randomUUID().toString();

        seatLockService.lockSeat(targetSeatId, userId);
        BookingResponse first = bookingService.checkout(userId, targetSeatId, idempotencyKey);
        BookingResponse retry = bookingService.checkout(userId, targetSeatId, idempotencyKey);

        assertThat(first.status()).isEqualTo(BookingStatus.CONFIRMED);
        assertThat(retry.id()).isEqualTo(first.id());
        assertThat(retry.idempotencyKey()).isEqualTo(idempotencyKey);
        assertThat(bookingRepository.count()).isEqualTo(1);
    }

    @Test
    void manualLockRelease_allowsAnotherUserToAcquireLock() {
        long userA = 101L;
        long userB = 102L;

        seatLockService.lockSeat(targetSeatId, userA);
        assertThatThrownBy(() -> seatLockService.lockSeat(targetSeatId, userB))
            .isInstanceOf(ConflictException.class);

        seatLockService.unlockSeat(targetSeatId, userA, false);
        var lockB = seatLockService.lockSeat(targetSeatId, userB);
        assertThat(lockB.lockedByUserId()).isEqualTo(userB);
        assertThat(lockB.eventId()).isEqualTo(eventId);
    }
}
