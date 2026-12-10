package io.github.muszkarol.recanta.revocations.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class WebhookSignatureTest {

    static final Instant AT = Instant.ofEpochSecond(1_765_000_000L);

    @Test
    void matchesAKnownVector() {
        // printf '1765000000.{"a":1}' | openssl dgst -sha256 -hmac whsec_test
        String header = WebhookSignature.header(List.of(bytes("whsec_test")), AT, "{\"a\":1}");

        assertThat(header).isEqualTo("t=1765000000,v1=bff821b803d16fd6792090a808f6943d2c920f931b611f5bc0a3299fb108c453");
    }

    @Test
    void signsWithEverySecretDuringRotation() {
        String header = WebhookSignature.header(List.of(bytes("new"), bytes("old")), AT, "{}");

        assertThat(header.split(",")).hasSize(3);
        assertThat(header).contains("v1=" + WebhookSignature.hmac(bytes("old"), "1765000000.{}"));
    }

    @Test
    void needsASecret() {
        assertThatThrownBy(() -> WebhookSignature.header(List.of(), AT, "{}"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
