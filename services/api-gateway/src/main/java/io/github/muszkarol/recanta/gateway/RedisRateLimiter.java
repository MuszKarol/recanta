package io.github.muszkarol.recanta.gateway;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;

/**
 * Token bucket kept in Redis and updated atomically by a Lua script, so every gateway pod shares one bucket per
 * client. The script reads the clock from Redis to avoid skew between pods. When Redis is down the request is
 * let through: losing the limiter must not take agent traffic down.
 */
class RedisRateLimiter implements RateLimiter {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimiter.class);
    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> SCRIPT =
            RedisScript.of(new ClassPathResource("scripts/token_bucket.lua"), List.class);

    private final StringRedisTemplate redis;
    private final Counter failures;

    RedisRateLimiter(StringRedisTemplate redis, MeterRegistry meters) {
        this.redis = redis;
        this.failures = Counter.builder("recanta.gateway.rate_limit.failures")
                .description("Requests let through because the rate limiter was unavailable")
                .register(meters);
    }

    @Override
    public Decision tryAcquire(String clientId, RateLimitProperties.Limit limit) {
        try {
            List<?> result = redis.execute(SCRIPT, List.of("recanta:rate:{" + clientId + "}"),
                    Integer.toString(limit.replenishPerSecond()), Integer.toString(limit.burst()), "1");
            if (result == null || result.size() < 3) {
                throw new IllegalStateException("unexpected rate limit script result");
            }
            return new Decision(((Number) result.get(0)).longValue() == 1, ((Number) result.get(1)).longValue(),
                    ((Number) result.get(2)).longValue());
        } catch (DataAccessException | IllegalStateException e) {
            failures.increment();
            log.warn("Rate limiter unavailable, letting request through: {}", e.getMessage());
            return Decision.allow(limit.burst());
        }
    }
}
