package io.github.muszkarol.recanta.models.adapter.cache;

import io.github.muszkarol.recanta.models.application.EmbeddingCache;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.RedisSerializer;

/**
 * Keeps vectors in Redis (Valkey) under a key made of the tenant, the model and a SHA-256 of the input, so the text
 * itself is never stored and one tenant cannot learn from timing what another has embedded.
 */
public class RedisEmbeddingCache implements EmbeddingCache {

    private static final Logger log = LoggerFactory.getLogger(RedisEmbeddingCache.class);
    private static final String PREFIX = "recanta:emb:v1:";

    private final RedisTemplate<String, byte[]> redis;
    private final Duration ttl;

    public RedisEmbeddingCache(RedisConnectionFactory connections, Duration ttl) {
        this.redis = new RedisTemplate<>();
        redis.setConnectionFactory(connections);
        redis.setKeySerializer(RedisSerializer.string());
        redis.setValueSerializer(RedisSerializer.byteArray());
        redis.afterPropertiesSet();
        this.ttl = ttl;
    }

    @Override
    public List<float @Nullable []> get(String tenantId, String model, List<String> inputs) {
        try {
            List<byte[]> values = redis.opsForValue().multiGet(inputs.stream().map(i -> key(tenantId, model, i))
                    .toList());
            if (values == null || values.size() != inputs.size()) {
                return Collections.nCopies(inputs.size(), null);
            }
            return values.stream().map(RedisEmbeddingCache::decode).toList();
        } catch (DataAccessException e) {
            log.warn("Embedding cache unavailable, computing all vectors: {}", e.getMessage());
            return Collections.nCopies(inputs.size(), null);
        }
    }

    @Override
    public void put(String tenantId, String model, List<String> inputs, List<float[]> vectors) {
        long millis = ttl.toMillis();
        try {
            redis.executePipelined((RedisCallback<Object>) connection -> {
                for (int i = 0; i < inputs.size(); i++) {
                    connection.stringCommands().pSetEx(key(tenantId, model, inputs.get(i)).getBytes(
                            StandardCharsets.UTF_8), millis, encode(vectors.get(i)));
                }
                return null;
            });
        } catch (DataAccessException e) {
            log.warn("Embedding cache unavailable, vectors not kept: {}", e.getMessage());
        }
    }

    static String key(String tenantId, String model, String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return PREFIX + tenantId + ':' + model + ':' + Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    static byte[] encode(float[] vector) {
        ByteBuffer buffer = ByteBuffer.allocate(vector.length * Float.BYTES);
        buffer.asFloatBuffer().put(vector);
        return buffer.array();
    }

    static float @Nullable [] decode(byte @Nullable [] bytes) {
        if (bytes == null || bytes.length % Float.BYTES != 0) {
            return null;
        }
        float[] vector = new float[bytes.length / Float.BYTES];
        ByteBuffer.wrap(bytes).asFloatBuffer().get(vector);
        return vector;
    }
}
