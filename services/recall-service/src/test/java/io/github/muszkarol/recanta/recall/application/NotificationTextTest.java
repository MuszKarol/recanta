package io.github.muszkarol.recanta.recall.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.crypto.ReadLinks;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationChannel;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class NotificationTextTest {

    private static final Instant AT = Instant.parse("2026-12-01T10:15:00Z");

    private final ReadLinks links = new ReadLinks("s".repeat(40), "https://recanta.test/");

    @Test
    void readLinksAreSignedPerNotification() {
        String link = links.link("ntf_1");
        assertThat(link).startsWith("https://recanta.test/api/notifications/ntf_1/read?token=");
        String token = link.substring(link.indexOf("token=") + 6);
        assertThat(links.valid("ntf_1", token)).isTrue();
        assertThat(links.valid("ntf_2", token)).isFalse();
        assertThat(new ReadLinks("t".repeat(40), "https://recanta.test").valid("ntf_1", token)).isFalse();
    }

    @Test
    void shortSecretsAreRejected() {
        assertThatThrownBy(() -> new ReadLinks("short", "https://recanta.test"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @EnumSource(RecallType.class)
    void everyShippedTemplateRendersWithoutPlaceholders(RecallType type) {
        var templates = new NotificationTemplates(NotificationTextTest::shipped);
        NotificationTemplates.Message m = templates.render(recall(type), notification(), "https://link");

        assertThat(m.subject()).contains("rcl_1").doesNotContain("{{");
        assertThat(m.body()).contains("ans_1, ans_2", "https://link").doesNotContain("{{");
    }

    @Test
    void templateWithoutSubjectLineFails() {
        var templates = new NotificationTemplates(type -> "Hello {{recallId}}");
        assertThatThrownBy(() -> templates.render(recall(RecallType.ERROR), notification(), "x"))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void subjectOnlyTemplateHasEmptyBody() {
        var templates = new NotificationTemplates(type -> "Subject: Recall {{recallId}}");
        NotificationTemplates.Message m = templates.render(recall(RecallType.ERROR), notification(), "x");

        assertThat(m.subject()).isEqualTo("Recall rcl_1");
        assertThat(m.body()).isEmpty();
    }

    private static Recall recall(RecallType type) {
        return Recall.open("rcl_1", "acme", type, Severity.HIGH, "Wrong refund period",
                new RecallScope(List.of("ver_1"), List.of(), List.of(), List.of(), null, null), "ver_2", "olga", AT,
                AT);
    }

    private static Notification notification() {
        return new Notification("ntf_1", "acme", "rcl_1", "anna", "USER", ExposureLevel.DELIVERED,
                List.of("ans_1", "ans_2"), NotificationChannel.EMAIL, "anna@acme.test", NotificationStatus.DRAFT, null,
                null, null);
    }

    private static String shipped(RecallType type) {
        try (InputStream in = NotificationTextTest.class.getResourceAsStream("/templates/" + type.name() + ".txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
