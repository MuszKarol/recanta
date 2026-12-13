package io.github.muszkarol.recanta.ledger;

import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param requestWait        how long an answer report waits for retrievals that are still in Kafka
 * @param retrievalRetention how long retrievals stay reportable
 * @param signing            local Ed25519 key (base64 PKCS#8 and X.509); ignored when OpenBao is configured
 * @param content            storage of question and answer text, off for every tenant by default
 */
@ConfigurationProperties("recanta.ledger")
public record LedgerProperties(
        @Nullable Duration requestWait,
        @Nullable Duration retrievalRetention,
        @Nullable Signing signing,
        @Nullable OpenBao openbao,
        @Nullable Content content) {

    public record Signing(@Nullable String keyId, @Nullable String privateKey, @Nullable String publicKey) {}

    public record OpenBao(@Nullable String url, @Nullable String token, @Nullable String key,
            @Nullable String contentKeyPrefix) {}

    /**
     * @param tenants   tenants whose agents may send question and answer text
     * @param masterKey base64 key of at least 32 bytes for local encryption; ignored when OpenBao is configured
     */
    public record Content(@Nullable List<String> tenants, @Nullable Duration retention,
            @Nullable Integer maxQuestionChars, @Nullable Integer maxAnswerChars, @Nullable String masterKey) {

        public Content {
            tenants = tenants == null ? List.of() : tenants.stream().filter(t -> !t.isBlank()).toList();
            retention = retention == null ? Duration.ofDays(30) : retention;
            maxQuestionChars = maxQuestionChars == null ? 8_000 : maxQuestionChars;
            maxAnswerChars = maxAnswerChars == null ? 32_000 : maxAnswerChars;
        }
    }

    public LedgerProperties {
        requestWait = requestWait == null ? Duration.ofSeconds(3) : requestWait;
        retrievalRetention = retrievalRetention == null ? Duration.ofDays(30) : retrievalRetention;
        content = content == null ? new Content(null, null, null, null, null) : content;
    }
}
