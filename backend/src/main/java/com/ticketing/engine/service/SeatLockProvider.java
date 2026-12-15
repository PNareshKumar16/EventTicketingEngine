package com.ticketing.engine.service;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface SeatLockProvider {

    record SeatLockInfo(Long ownerUserId, long remainingSeconds) {
    }

    boolean tryAcquireLock(Long seatId, Long userId, long ttlSeconds);

    Optional<SeatLockInfo> getLockInfo(Long seatId);

    Map<Long, SeatLockInfo> getLockInfoBatch(List<Long> seatIds);

    boolean releaseLockIfOwned(Long seatId, Long userId);

    void forceReleaseLock(Long seatId);
}
