package io.github.muszkarol.recanta.revocations;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param secretKey  base64 AES-256 key that seals webhook secrets at rest
 * @param secretGrace how long the previous signing secret stays valid after a rotation
 */
@ConfigurationProperties("recanta.revocations")
public record RevocationFeedProperties(
        @Nullable String secretKey,
        @Nullable Duration secretGrace,
        @Nullable Duration retryInitial,
        @Nullable Duration retryMax,
        @Nullable Integer maxAttempts,
        @Nullable Duration timeout,
        @Nullable Duration lease,
        @Nullable Integer batchSize,
        @Nullable Integer historySize) {

    public RevocationFeedProperties {
        secretGrace = secretGrace == null ? Duration.ofHours(24) : secretGrace;
        retryInitial = retryInitial == null ? Duration.ofSeconds(30) : retryInitial;
        retryMax = retryMax == null ? Duration.ofMinutes(30) : retryMax;
        maxAttempts = maxAttempts == null ? 10 : maxAttempts;
        timeout = timeout == null ? Duration.ofSeconds(5) : timeout;
        lease = lease == null ? Duration.ofMinutes(1) : lease;
        batchSize = batchSize == null ? 50 : batchSize;
        historySize = historySize == null ? 50 : historySize;
    }
}
