package io.github.muszkarol.recanta.gateway;

/** Admission check for one request of a client. */
public interface RateLimiter {

    Decision tryAcquire(String clientId, RateLimitProperties.Limit limit);

    /**
     * @param remaining         whole tokens left after this request
     * @param retryAfterSeconds when a denied client may try again; 0 when allowed
     */
    record Decision(boolean allowed, long remaining, long retryAfterSeconds) {

        static Decision allow(long remaining) {
            return new Decision(true, remaining, 0);
        }
    }
}
