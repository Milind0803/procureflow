package com.procureflow.security;

import java.time.Duration;
import java.util.List;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "app.rate-limit.store", havingValue = "redis", matchIfMissing = true)
class RedisAttemptStore implements AttemptStore {
    // INCR and EXPIRE in one script, so a crash can never leave a counter without a TTL.
    private static final DefaultRedisScript<Long> INCR = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]) "
                    + "if c == 1 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end return c", Long.class);

    private final StringRedisTemplate redis;

    RedisAttemptStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public long increment(String key, Duration window) {
        Long value = redis.execute(INCR, List.of(key), String.valueOf(window.toSeconds()));
        return value == null ? 0 : value;
    }

    @Override
    public long current(String key) {
        String v = redis.opsForValue().get(key);
        return v == null ? 0 : Long.parseLong(v);
    }

    @Override
    public void reset(String key) {
        redis.delete(key);
    }
}
