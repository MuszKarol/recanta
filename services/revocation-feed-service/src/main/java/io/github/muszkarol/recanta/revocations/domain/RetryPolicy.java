package io.github.muszkarol.recanta.revocations.domain;

import java.time.Duration;

/** Exponential backoff: {@code initial * 2^(attempt-1)}, capped at {@code max}; gives up after {@code maxAttempts}. */
public record RetryPolicy(Duration initial, Duration max, int maxAttempts) {

    public RetryPolicy {
        if (initial.isNegative() || initial.isZero() || max.compareTo(initial) < 0 || maxAttempts < 1) {
            throw new IllegalArgumentException("Invalid retry policy");
        }
    }

    public Duration delayAfter(int attempt) {
        int shift = Math.min(Math.max(attempt - 1, 0), 30);
        Duration delay = initial.multipliedBy(1L << shift);
        return delay.compareTo(max) > 0 ? max : delay;
    }
}
