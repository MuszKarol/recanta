package io.github.muszkarol.recanta.sdk;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.sdk.model.WebhookEvent;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class WebhookVerifierTest {

    static final String SECRET = "whsec_test";
    static final String BODY = "{\"event\":\"revocation.issued\",\"deliveryId\":\"whd_1\",\"revocation\":{"
            + "\"tenantId\":\"acme\",\"revocationId\":\"rev_1\",\"recallId\":\"rcl_1\",\"agentId\":\"support-bot\","
            + "\"type\":\"ERROR\",\"severity\":\"HIGH\",\"documentId\":\"doc_1\",\"versionIds\":[\"ver_1\"],"
            + "\"chunkIds\":[\"chk_1\",\"chk_2\"],\"replacementVersionId\":null,"
            + "\"issuedAt\":\"2025-12-06T05:46:40Z\",\"ackDeadline\":\"2025-12-06T06:46:40Z\"}}";
    // printf '1765000000.%s' "$BODY" | openssl dgst -sha256 -hmac whsec_test
    static final String V1 = "44348779db65ea008289665dc6c1a9b1b90c4f8c8e7619929be8a5c4a12e5756";

    final Clock clock = Clock.fixed(Instant.ofEpochSecond(1_765_000_100L), ZoneOffset.UTC);

    WebhookVerifier verifier(String... secrets) {
        return new WebhookVerifier(List.of(secrets), Duration.ofMinutes(5), clock);
    }

    @Test
    void refusesEmptySecrets() {
        assertThatThrownBy(() -> verifier(SECRET, "")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void verifiesAndParsesTheRevocation() {
        WebhookEvent event = verifier(SECRET).verify("t=1765000000,v1=" + V1, BODY);

        assertThat(event.deliveryId()).isEqualTo("whd_1");
        assertThat(event.revocation().chunkIds()).containsExactly("chk_1", "chk_2");
        assertThat(event.revocation().status()).isEqualTo("ISSUED");
    }

    @Test
    void acceptsAnyMatchingSecretDuringRotation() {
        assertThat(verifier("whsec_new", SECRET).verify("t=1765000000,v1=00ff,v1=" + V1, BODY).event())
                .isEqualTo("revocation.issued");
    }

    @Test
    void rejectsTamperingWrongSecretsAndReplays() {
        assertInvalid(verifier(SECRET), "t=1765000000,v1=" + V1, BODY.replace("chk_2", "chk_3"));
        assertInvalid(verifier("whsec_other"), "t=1765000000,v1=" + V1, BODY);
        assertInvalid(new WebhookVerifier(List.of(SECRET), Duration.ofSeconds(30), clock), "t=1765000000,v1=" + V1,
                BODY);
        assertInvalid(verifier(SECRET), "v1=" + V1, BODY);
        assertInvalid(verifier(SECRET), "t=x,v1=zz", BODY);
        assertInvalid(verifier(SECRET), null, BODY);
    }

    static void assertInvalid(WebhookVerifier verifier, String header, String body) {
        assertThatThrownBy(() -> verifier.verify(header, body)).isInstanceOfSatisfying(RecantaException.class,
                e -> assertThat(e.code()).isEqualTo(WebhookVerifier.INVALID_SIGNATURE));
    }
}
