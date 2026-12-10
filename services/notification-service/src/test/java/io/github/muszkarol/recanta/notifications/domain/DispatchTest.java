package io.github.muszkarol.recanta.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.retry.RetryPolicy;
import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DispatchTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");
    static final RetryPolicy RETRY = new RetryPolicy(Duration.ofMinutes(1), Duration.ofMinutes(10), 3);

    static Dispatch pending(String notificationId, NotificationKind kind) {
        return new Dispatch("ndp_" + notificationId + "_" + kind, "acme", notificationId, "rcl_1", "anna", kind,
                RecallType.ERROR, Severity.MEDIUM, Map.of("reason", "Wrong rate"), DispatchStatus.PENDING, null, 0,
                T0, null, T0, null);
    }

    @Test
    void retriesWithBackoffThenFails() {
        Dispatch once = pending("ntf_1", NotificationKind.INITIAL).attemptFailed("SMTP down", RETRY, T0);
        assertThat(once.status()).isEqualTo(DispatchStatus.PENDING);
        assertThat(once.nextAttemptAt()).isEqualTo(T0.plusSeconds(60));

        Dispatch last = once.attemptFailed("x", RETRY, T0).attemptFailed("still down", RETRY, T0.plusSeconds(300));
        assertThat(last.status()).isEqualTo(DispatchStatus.FAILED);
        assertThat(last.attempts()).isEqualTo(3);
        assertThat(last.completedAt()).isEqualTo(T0.plusSeconds(300));
        assertThat(last.lastError()).isEqualTo("still down");
    }

    @Test
    void recordsTheChannelThatWorked() {
        Dispatch sent = pending("ntf_1", NotificationKind.INITIAL).sent(NotificationChannel.SLACK, T0);

        assertThat(sent.status()).isEqualTo(DispatchStatus.SENT);
        assertThat(sent.channel()).isEqualTo(NotificationChannel.SLACK);
        assertThat(sent.attempts()).isEqualTo(1);
    }

    @Test
    void truncatesLongErrors() {
        assertThat(pending("ntf_1", NotificationKind.INITIAL).failed("e".repeat(2000), T0).lastError()).hasSize(500);
    }
}
