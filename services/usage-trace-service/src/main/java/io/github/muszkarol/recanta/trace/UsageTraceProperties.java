package io.github.muszkarol.recanta.trace;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param requestWait how long an answer report waits for retrievals that are still in Kafka
 * @param signing     local Ed25519 key (base64 PKCS#8 and X.509); ignored when OpenBao is configured
 */
@ConfigurationProperties("recanta.trace")
public record UsageTraceProperties(
        @Nullable Duration requestWait,
        @Nullable Duration retention,
        @Nullable String anchorBucket,
        int maxQueryRows,
        @Nullable Signing signing,
        @Nullable OpenBao openbao) {

    public record Signing(@Nullable String keyId, @Nullable String privateKey, @Nullable String publicKey) {}

    public record OpenBao(@Nullable String url, @Nullable String token, @Nullable String key) {}

    public UsageTraceProperties {
        requestWait = requestWait == null ? Duration.ofSeconds(3) : requestWait;
        retention = retention == null ? Duration.ofDays(730) : retention;
        anchorBucket = anchorBucket == null ? "recanta-trace-anchors" : anchorBucket;
        maxQueryRows = maxQueryRows <= 0 ? 1000 : maxQueryRows;
    }
}
