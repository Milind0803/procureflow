package com.procureflow.security;

import java.time.Duration;

/** Counter with a time window, used for rate limiting and login throttling. */
public interface AttemptStore {
    long increment(String key, Duration window);

    long current(String key);

    void reset(String key);
}
