package com.ticketing.engine.service;

import java.time.Instant;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Thread-safe in-memory distributed lock fallback with SETNX + TTL semantics
 * used by the local Windows profile and integration tests.
 */
@Component
@ConditionalOnProperty(name = "app.lock.provider", havingValue = "memory")
public class InMemorySeatLockProvider implements SeatLockProvider {

    private record LockEntry(Long ownerUserId, Instant expiresAt) {
        boolean isExpired(Instant now) {
            return !expiresAt.isAfter(now);
        }
    }

    private final ConcurrentHashMap<Long, LockEntry> locks = new ConcurrentHashMap<>();

    @Override
    public boolean tryAcquireLock(Long seatId, Long userId, long ttlSeconds) {
        Instant now = Instant.now();
        AtomicBoolean acquired = new AtomicBoolean(false);
        locks.compute(seatId, (id, existing) -> {
            if (existing == null || existing.isExpired(now)) {
                acquired.set(true);
                return new LockEntry(userId, now.plusSeconds(ttlSeconds));
            }
            return existing;
        });
        return acquired.get();
    }

    @Override
    public Optional<SeatLockInfo> getLockInfo(Long seatId) {
        Instant now = Instant.now();
        LockEntry entry = locks.computeIfPresent(seatId, (id, existing) ->
            existing.isExpired(now) ? null : existing
        );
        if (entry == null) {
            return Optional.empty();
        }
        long remaining = Math.max(1L, entry.expiresAt().getEpochSecond() - now.getEpochSecond());
        return Optional.of(new SeatLockInfo(entry.ownerUserId(), remaining));
    }

    @Override
    public Map<Long, SeatLockInfo> getLockInfoBatch(List<Long> seatIds) {
        if (seatIds == null || seatIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, SeatLockInfo> result = new HashMap<>();
        for (Long seatId : seatIds) {
            getLockInfo(seatId).ifPresent(info -> result.put(seatId, info));
        }
        return result;
    }

    @Override
    public boolean releaseLockIfOwned(Long seatId, Long userId) {
        AtomicBoolean released = new AtomicBoolean(false);
        locks.computeIfPresent(seatId, (id, existing) -> {
            if (existing.ownerUserId().equals(userId)) {
                released.set(true);
                return null;
            }
            return existing;
        });
        return released.get();
    }

    @Override
    public void forceReleaseLock(Long seatId) {
        locks.remove(seatId);
    }

    public void clearAll() {
        locks.clear();
    }
}
