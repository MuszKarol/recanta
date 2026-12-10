package io.github.muszkarol.recanta.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ReadLinksTest {

    private final ReadLinks links = new ReadLinks("k".repeat(32), "https://recanta.test/");

    @Test
    void signsTheNotificationId() {
        String link = links.link("ntf_1");
        String token = link.substring(link.indexOf("token=") + 6);

        assertThat(link).startsWith("https://recanta.test/api/notifications/ntf_1/read?token=");
        assertThat(links.valid("ntf_1", token)).isTrue();
        assertThat(links.valid("ntf_2", token)).isFalse();
    }

    @Test
    void rejectsShortSecrets() {
        assertThatThrownBy(() -> new ReadLinks("short", "x")).isInstanceOf(IllegalArgumentException.class);
    }
}
