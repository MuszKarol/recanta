package io.github.muszkarol.recanta.commons.retry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class RetryPolicyTest {

    private static final RetryPolicy RETRY = new RetryPolicy(Duration.ofSeconds(30), Duration.ofMinutes(5), 3);

    @Test
    void backsOffExponentiallyUpToTheCap() {
        assertThat(RETRY.delayAfter(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(RETRY.delayAfter(3)).isEqualTo(Duration.ofMinutes(2));
        assertThat(RETRY.delayAfter(10)).isEqualTo(Duration.ofMinutes(5));
        assertThat(RETRY.delayAfter(1000)).isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void rejectsPoliciesThatCannotWork() {
        assertThatThrownBy(() -> new RetryPolicy(Duration.ZERO, Duration.ofMinutes(5), 3))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RetryPolicy(Duration.ofMinutes(5), Duration.ofSeconds(30), 3))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RetryPolicy(Duration.ofSeconds(30), Duration.ofMinutes(5), 0))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
