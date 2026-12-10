package io.github.muszkarol.recanta.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplateTextTest {

    static final TemplateText TEXT = new TemplateText("Correction to answer {{answers}}",
            "We recalled {{recallId}}: {{reason}}\nNew version: {{replacement}}\nConfirm: {{ readLink }}");

    @Test
    void rendersValuesAndTheReadLink() {
        Message m = TEXT.render(Map.of("answers", "ans_1", "recallId", "rcl_1", "reason", "Wrong rate $5 \\d"),
                "https://r.test/read?token=x", false);

        assertThat(m.subject()).isEqualTo("Correction to answer ans_1");
        assertThat(m.body()).isEqualTo(
                "We recalled rcl_1: Wrong rate $5 \\d\nNew version: -\nConfirm: https://r.test/read?token=x");
        assertThat(m.readLink()).isEqualTo("https://r.test/read?token=x");
    }

    @Test
    void marksReminders() {
        assertThat(TEXT.render(Map.of(), "l", true).subject()).startsWith("Reminder: Correction");
    }

    @Test
    void requiresTheReadLink() {
        assertThatThrownBy(() -> new TemplateText("Subject", "Body without link"))
                .isInstanceOf(NotificationException.class).hasMessageContaining("readLink");
    }

    @Test
    void rejectsUnknownPlaceholders() {
        assertThatThrownBy(() -> new TemplateText("Hi {{firstName}}", "{{readLink}}"))
                .isInstanceOf(NotificationException.class).hasMessageContaining("firstName");
    }

    @Test
    void rejectsMultiLineOrEmptySubjects() {
        assertThatThrownBy(() -> new TemplateText("Line one\nline two", "{{readLink}}"))
                .isInstanceOf(NotificationException.class);
        assertThatThrownBy(() -> new TemplateText("  ", "{{readLink}}")).isInstanceOf(NotificationException.class);
    }
}
