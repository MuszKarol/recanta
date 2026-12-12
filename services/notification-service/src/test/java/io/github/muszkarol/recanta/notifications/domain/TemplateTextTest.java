package io.github.muszkarol.recanta.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TemplateTextTest {

    static final TemplateText TEXT = new TemplateText("Correction to answer {{answers}}",
            "We recalled {{recallId}}: {{reason}}\nNew version: {{replacement}}\nConfirm: {{ readLink }}");

    @Test
    void rendersValuesAndTheReadLink() {
        Message m = TEXT.render(Map.of("answers", "ans_1", "recallId", "rcl_1", "reason", "Wrong rate $5 \\d"),
                "https://r.test/read?token=x", NotificationKind.INITIAL);

        assertThat(m.subject()).isEqualTo("Correction to answer ans_1");
        assertThat(m.body()).isEqualTo(
                "We recalled rcl_1: Wrong rate $5 \\d\nNew version: -\nConfirm: https://r.test/read?token=x");
        assertThat(m.readLink()).isEqualTo("https://r.test/read?token=x");
    }

    @Test
    void marksReminders() {
        assertThat(TEXT.render(Map.of(), "l", NotificationKind.REMINDER).subject())
                .startsWith("Reminder: Correction");
    }

    @Test
    void appendsCorrectedAnswersWhenTheTemplateDoesNotPlaceThem() {
        Message m = TEXT.render(Map.of("recallId", "rcl_1", "corrections", "ans_1: The rate is 5%."), "l",
                NotificationKind.CORRECTION);

        assertThat(m.subject()).startsWith("Correction: ");
        assertThat(m.body()).endsWith("Confirm: l\n\nCorrected answers:\nans_1: The rate is 5%.");
    }

    @Test
    void placesCorrectedAnswersWhereTheTemplateSays() {
        TemplateText text = new TemplateText("Recall {{recallId}}", "{{corrections}}\n{{readLink}}");

        Message m = text.render(Map.of("corrections", "ans_1: fixed"), "l", NotificationKind.CORRECTION);

        assertThat(m.body()).isEqualTo("ans_1: fixed\nl");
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
