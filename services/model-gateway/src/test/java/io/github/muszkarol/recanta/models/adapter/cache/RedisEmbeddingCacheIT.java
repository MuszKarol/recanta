package io.github.muszkarol.recanta.models.adapter.cache;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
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
@Testcontainers(disabledWithoutDocker = true)
class RedisEmbeddingCacheIT {

    @Container
    static final GenericContainer<?> VALKEY = new GenericContainer<>("valkey/valkey:9.2-alpine")
            .withExposedPorts(6379);

    static LettuceConnectionFactory connections;
    static RedisEmbeddingCache cache;

    @BeforeAll
    static void connect() {
        connections = new LettuceConnectionFactory(new RedisStandaloneConfiguration(VALKEY.getHost(),
                VALKEY.getMappedPort(6379)));
        connections.afterPropertiesSet();
        connections.start();
        cache = new RedisEmbeddingCache(connections, Duration.ofMinutes(5));
    }

    @AfterAll
    static void close() {
        connections.destroy();
    }

    @Test
    void keepsVectorsPerTenantUnderAHashOfTheInputWithAnExpiry() {
        cache.put("acme", "bge-m3", List.of("Jan Kowalski", "b"), List.of(new float[] {0.25f, -1}, new float[] {3}));

        assertThat(cache.get("acme", "bge-m3", List.of("b", "missing", "Jan Kowalski")))
                .containsExactly(new float[] {3}, null, new float[] {0.25f, -1});
        assertThat(cache.get("globex", "bge-m3", List.of("b"))).containsOnlyNulls();

        var redis = new StringRedisTemplate(connections);
        var keys = redis.keys("recanta:emb:v1:*");
        assertThat(keys).hasSize(2).noneMatch(k -> k.contains("Kowalski"));
        assertThat(redis.getExpire(keys.iterator().next())).isBetween(1L, 300L);
    }

    @Test
    void anUnreachableServerIsAMiss() {
        var down = new LettuceConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", 1));
        down.afterPropertiesSet();
        down.start();
        var unavailable = new RedisEmbeddingCache(down, Duration.ofMinutes(5));

        unavailable.put("acme", "bge-m3", List.of("a"), List.of(new float[] {1}));
        assertThat(unavailable.get("acme", "bge-m3", List.of("a", "b"))).hasSize(2).containsOnlyNulls();
        down.destroy();
    }
}
