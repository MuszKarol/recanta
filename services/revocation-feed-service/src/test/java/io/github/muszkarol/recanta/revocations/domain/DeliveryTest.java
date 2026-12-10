package io.github.muszkarol.recanta.revocations.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class DeliveryTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");
    static final RetryPolicy RETRY = new RetryPolicy(Duration.ofSeconds(30), Duration.ofMinutes(5), 3);

    static Delivery pending() {
        return new Delivery("whd_1", "acme", "rev_1", "support-bot", URI.create("https://bot.example.com/hook"),
                "{}", DeliveryStatus.PENDING, 0, T0, null, null, T0, null);
    }

    @Test
    void backsOffExponentiallyUpToTheCap() {
        assertThat(RETRY.delayAfter(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(RETRY.delayAfter(3)).isEqualTo(Duration.ofMinutes(2));
        assertThat(RETRY.delayAfter(10)).isEqualTo(Duration.ofMinutes(5));
        assertThat(RETRY.delayAfter(1000)).isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void schedulesTheNextAttemptAfterAFailure() {
        Delivery d = pending().attemptFailed(503, "HTTP 503", RETRY, T0);

        assertThat(d.status()).isEqualTo(DeliveryStatus.PENDING);
        assertThat(d.attempts()).isEqualTo(1);
        assertThat(d.nextAttemptAt()).isEqualTo(T0.plusSeconds(30));
        assertThat(d.lastStatusCode()).isEqualTo(503);
        assertThat(d.completedAt()).isNull();
    }

    @Test
    void failsOnceTheAttemptsRunOut() {
        Delivery d = pending().attemptFailed(null, "x".repeat(800), RETRY, T0)
                .attemptFailed(null, "timeout", RETRY, T0.plusSeconds(30))
                .attemptFailed(500, "HTTP 500", RETRY, T0.plusSeconds(90));

        assertThat(d.status()).isEqualTo(DeliveryStatus.FAILED);
        assertThat(d.attempts()).isEqualTo(3);
        assertThat(d.completedAt()).isEqualTo(T0.plusSeconds(90));
    }

    @Test
    void truncatesLongErrors() {
        assertThat(pending().attemptFailed(null, "x".repeat(800), RETRY, T0).lastError()).hasSize(500);
    }

    @Test
    void recordsSuccess() {
        Delivery d = pending().succeeded(204, T0.plusSeconds(1));

        assertThat(d.status()).isEqualTo(DeliveryStatus.DELIVERED);
        assertThat(d.attempts()).isEqualTo(1);
        assertThat(d.lastStatusCode()).isEqualTo(204);
    }
}
