package io.github.muszkarol.recanta.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Tag("integration")
@Testcontainers
class RedisRateLimiterIT {

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>("valkey/valkey:8-alpine").withExposedPorts(6379);

    static LettuceConnectionFactory factory;

    @BeforeAll
    static void connect() {
        factory = new LettuceConnectionFactory(
                new RedisStandaloneConfiguration(REDIS.getHost(), REDIS.getMappedPort(6379)));
        factory.afterPropertiesSet();
    }

    @AfterAll
    static void disconnect() {
        factory.destroy();
    }

    @Test
    void allowsTheBurstThenAsksTheClientToWait() {
        var limiter = new RedisRateLimiter(new StringRedisTemplate(factory), new SimpleMeterRegistry());
        var limit = new RateLimitProperties.Limit(1, 3);

        assertThat(limiter.tryAcquire("burst-client", limit)).isEqualTo(new RateLimiter.Decision(true, 2, 0));
        assertThat(limiter.tryAcquire("burst-client", limit).allowed()).isTrue();
        assertThat(limiter.tryAcquire("burst-client", limit).allowed()).isTrue();
        RateLimiter.Decision denied = limiter.tryAcquire("burst-client", limit);

        assertThat(denied.allowed()).isFalse();
        assertThat(denied.retryAfterSeconds()).isEqualTo(1);
        assertThat(limiter.tryAcquire("other-client", limit).allowed()).isTrue();
    }
}
