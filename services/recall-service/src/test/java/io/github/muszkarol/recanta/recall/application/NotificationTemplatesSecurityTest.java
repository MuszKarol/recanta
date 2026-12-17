package io.github.muszkarol.recanta.recall.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationChannel;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
@Tag("security")
class NotificationTemplatesSecurityTest {

    private static final Instant AT = Instant.parse("2026-12-01T10:15:00Z");
    private static final String LINK = "https://recanta.test/api/notifications/ntf_1/read?token=abc";

    private final NotificationTemplates templates = new NotificationTemplates(type ->
            "Subject: Recall {{recallId}}: {{reason}}\nAnswers {{answers}}: {{reason}}\nConfirm: {{readLink}}");

    @ParameterizedTest
    @ValueSource(strings = {"x\r\nBcc: attacker@evil.test", "x\nBcc: attacker@evil.test", "x\rBcc: a@evil.test",
            "x\u0085Bcc: a@evil.test", "x\u2028y", "x\u2029y", "x\u000By", "x\fy", "x\u0000y"})
    void keepsTheSubjectOnOneLine(String reason) {
        NotificationTemplates.Message m = templates.render(recall(reason), notification(), LINK);

        assertThat(m.subject()).startsWith("Recall rcl_1: x")
                .doesNotContain("\r", "\n", "\u0085", "\u2028", "\u2029", "\u000B", "\f", "\u0000");
        assertThat(m.body()).contains("Confirm: " + LINK);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{{readLink}}", "{{answers}}", "{{recallId}}", "{{corrections}}", "{{{{readLink}}}}",
            "{{unknown}}"})
    void doesNotExpandPlaceholdersInsideValues(String reason) {
        NotificationTemplates.Message m = templates.render(recall(reason), notification(), LINK);

        assertThat(m.subject()).isEqualTo("Recall rcl_1: " + reason);
        assertThat(m.body()).containsOnlyOnce(LINK).contains("Answers ans_1, ans_2: " + reason + "\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {"$1", "$0", "\\", "\\$", "${x}", "$"})
    void keepsRegexReplacementCharactersLiterally(String reason) {
        assertThat(templates.render(recall(reason), notification(), LINK).subject())
                .isEqualTo("Recall rcl_1: " + reason);
    }

    @Test
    void leavesUnknownPlaceholdersOfTheTemplateAlone() {
        var custom = new NotificationTemplates(type -> "Subject: {{nope}}\n{{readLink}}");

        assertThat(custom.render(recall("r"), notification(), LINK).subject()).isEqualTo("{{nope}}");
    }

    @Test
    void acceptsTemplatesWithWindowsLineEnds() {
        var custom = new NotificationTemplates(type -> "Subject: Recall {{recallId}}\r\nBody {{readLink}}\r\n");
        NotificationTemplates.Message m = custom.render(recall("r"), notification(), LINK);

        assertThat(m.subject()).isEqualTo("Recall rcl_1");
        assertThat(m.body()).isEqualTo("Body " + LINK);
    }

    @Test
    void correctionsKeepTheSubjectOnOneLine() {
        NotificationTemplates.Message m = templates.correction(recall("a\nb"), notification(), LINK, "ans_1: x\ny");

        assertThat(m.subject()).isEqualTo("Correction: Recall rcl_1: a b");
        assertThat(m.body()).endsWith("Corrected answers:\nans_1: x\ny");
    }

    private static Recall recall(String reason) {
        return Recall.open("rcl_1", "acme", RecallType.ERROR, Severity.HIGH, reason,
                new RecallScope(List.of("ver_1"), List.of(), List.of(), List.of(), null, null), "ver_2", "olga", AT,
                AT);
    }

    private static Notification notification() {
        return new Notification("ntf_1", "acme", "rcl_1", "anna", "USER", ExposureLevel.DELIVERED,
                List.of("ans_1", "ans_2"), NotificationChannel.EMAIL, "anna@acme.test", NotificationStatus.DRAFT, null,
                null, null);
    }
}
