package io.github.muszkarol.recanta.ledger;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param requestWait        how long an answer report waits for retrievals that are still in Kafka
 * @param retrievalRetention how long retrievals stay reportable
 * @param signing            local Ed25519 key (base64 PKCS#8 and X.509); ignored when OpenBao is configured
 */
@ConfigurationProperties("recanta.ledger")
public record LedgerProperties(
        @Nullable Duration requestWait,
        @Nullable Duration retrievalRetention,
        @Nullable Signing signing,
        @Nullable OpenBao openbao) {

    public record Signing(@Nullable String keyId, @Nullable String privateKey, @Nullable String publicKey) {}

    public record OpenBao(@Nullable String url, @Nullable String token, @Nullable String key) {}

    public LedgerProperties {
        requestWait = requestWait == null ? Duration.ofSeconds(3) : requestWait;
        retrievalRetention = retrievalRetention == null ? Duration.ofDays(30) : retrievalRetention;
    }
}
