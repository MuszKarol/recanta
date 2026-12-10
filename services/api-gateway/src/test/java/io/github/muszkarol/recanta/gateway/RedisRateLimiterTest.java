package io.github.muszkarol.recanta.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

class RedisRateLimiterTest {

    @Test
    void letsRequestsThroughWhenRedisIsDown() {
        var factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("localhost", 1),
                LettuceClientConfiguration.builder().commandTimeout(Duration.ofMillis(200)).build());
        factory.afterPropertiesSet();
        var meters = new SimpleMeterRegistry();
        try {
            var limiter = new RedisRateLimiter(new StringRedisTemplate(factory), meters);

            RateLimiter.Decision decision = limiter.tryAcquire("support-bot", new RateLimitProperties.Limit(1, 2));

            assertThat(decision.allowed()).isTrue();
            assertThat(meters.counter("recanta.gateway.rate_limit.failures").count()).isEqualTo(1);
        } finally {
            factory.destroy();
        }
    }

    @Test
    void clientOverridesReplaceTheDefaultLimit() {
        var properties = new RateLimitProperties(10, null,
                java.util.Map.of("batch-importer", new RateLimitProperties.Limit(2, 4)));

        assertThat(properties.limitFor("support-bot")).isEqualTo(new RateLimitProperties.Limit(10, 20));
        assertThat(properties.limitFor("batch-importer")).isEqualTo(new RateLimitProperties.Limit(2, 4));
    }
}
