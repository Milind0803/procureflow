package com.procureflow.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** For tests and single-instance local runs only. */
@Component
@ConditionalOnProperty(name = "app.rate-limit.store", havingValue = "memory")
class MemoryAttemptStore implements AttemptStore {
    private record Counter(long count, Instant expires) {}

    private final Map<String, Counter> counters = new ConcurrentHashMap<>();

    @Override
    public long increment(String key, Duration window) {
        return counters.compute(key, (k, c) -> c == null || c.expires().isBefore(Instant.now())
                ? new Counter(1, Instant.now().plus(window))
                : new Counter(c.count() + 1, c.expires())).count();
    }

    @Override
    public long current(String key) {
        Counter c = counters.get(key);
        return c == null || c.expires().isBefore(Instant.now()) ? 0 : c.count();
    }

    @Override
    public void reset(String key) {
        counters.remove(key);
    }
}
