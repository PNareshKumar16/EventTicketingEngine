package com.ticketing.engine.service;

import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.lock.provider", havingValue = "redis", matchIfMissing = true)
public class RedisSeatLockProvider implements SeatLockProvider {

    private static final String LOCK_KEY_PREFIX = "seat_lock:";

    private static final DefaultRedisScript<Long> RELEASE_IF_OWNED_SCRIPT = new DefaultRedisScript<>(
        "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
        Long.class
    );

    private final StringRedisTemplate redisTemplate;

    public RedisSeatLockProvider(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean tryAcquireLock(Long seatId, Long userId, long ttlSeconds) {
        Boolean acquired = redisTemplate.opsForValue()
            .setIfAbsent(lockKey(seatId), userId.toString(), Duration.ofSeconds(ttlSeconds));
        return Boolean.TRUE.equals(acquired);
    }

    @Override
    public Optional<SeatLockInfo> getLockInfo(Long seatId) {
        String key = lockKey(seatId);
        String ownerValue = redisTemplate.opsForValue().get(key);
        if (ownerValue == null) {
            return Optional.empty();
        }
        Long ttl = redisTemplate.getExpire(key, TimeUnit.SECONDS);
        long remaining = (ttl != null && ttl > 0) ? ttl : 1L;
        return Optional.of(new SeatLockInfo(Long.parseLong(ownerValue), remaining));
    }

    @Override
    public Map<Long, SeatLockInfo> getLockInfoBatch(List<Long> seatIds) {
        if (seatIds == null || seatIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<String> keys = seatIds.stream().map(this::lockKey).toList();
        List<String> values = redisTemplate.opsForValue().multiGet(keys);
        if (values == null) {
            return Collections.emptyMap();
        }

        List<Object> ttlResults = redisTemplate.executePipelined(new SessionCallback<>() {
            @Override
            @SuppressWarnings("unchecked")
            public Object execute(RedisOperations operations) {
                for (String key : keys) {
                    operations.getExpire(key, TimeUnit.SECONDS);
                }
                return null;
            }
        });

        Map<Long, SeatLockInfo> result = new HashMap<>();
        for (int i = 0; i < seatIds.size(); i++) {
            String ownerValue = i < values.size() ? values.get(i) : null;
            if (ownerValue != null) {
                Long ttl = (ttlResults != null && i < ttlResults.size() && ttlResults.get(i) instanceof Number num)
                    ? num.longValue()
                    : null;
                long remaining = (ttl != null && ttl > 0) ? ttl : 1L;
                result.put(seatIds.get(i), new SeatLockInfo(Long.parseLong(ownerValue), remaining));
            }
        }
        return result;
    }

    @Override
    public boolean releaseLockIfOwned(Long seatId, Long userId) {
        Long deleted = redisTemplate.execute(
            RELEASE_IF_OWNED_SCRIPT,
            List.of(lockKey(seatId)),
            userId.toString()
        );
        return deleted != null && deleted > 0;
    }

    @Override
    public void forceReleaseLock(Long seatId) {
        redisTemplate.delete(lockKey(seatId));
    }

    private String lockKey(Long seatId) {
        return LOCK_KEY_PREFIX + seatId;
    }
}
