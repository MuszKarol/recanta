package io.github.muszkarol.recanta.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import java.util.Map;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
@Tag("security")
class TemplateTextSecurityTest {

    private static final String LINK = "https://recanta.test/api/notifications/ntf_1/read?token=abc";
    private static final TemplateText TEXT = new TemplateText("Recall {{recallId}}: {{reason}}",
            "Answers {{answers}} were recalled: {{reason}}\nConfirm: {{readLink}}");

    @ParameterizedTest
    @ValueSource(strings = {"{{readLink}}", "{{ readLink }}", "{{recallId}}", "{{corrections}}", "{{{{readLink}}}}",
            "{{unknown}}"})
    void doesNotExpandPlaceholdersInsideValues(String value) {
        Message m = TEXT.render(Map.of("reason", value, "recallId", "rcl_1"), LINK, NotificationKind.INITIAL);

        assertThat(m.body()).contains(value).containsOnlyOnce(LINK);
        assertThat(m.subject()).contains(value).doesNotContain(LINK);
    }

    @ParameterizedTest
    @ValueSource(strings = {"$1", "$0", "\\", "\\$", "${x}", "$", "\\1", "$g"})
    void keepsRegexReplacementCharactersLiterally(String value) {
        Message m = TEXT.render(Map.of("reason", value), LINK, NotificationKind.INITIAL);

        assertThat(m.body()).contains("recalled: " + value + "\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {"x\r\nBcc: attacker@evil.test", "x\nBcc: attacker@evil.test", "x\rBcc: a@evil.test",
            "x\u0085Bcc: a@evil.test", "x\u2028Bcc: a@evil.test", "x\u2029y", "x\u000Bvt", "x\fy"})
    void keepsTheSubjectOnOneLine(String value) {
        Message m = TEXT.render(Map.of("reason", value), LINK, NotificationKind.INITIAL);

        assertThat(m.subject()).doesNotContain("\r", "\n", "\u0085", "\u2028", "\u2029", "\u000B", "\f");
    }

    @ParameterizedTest
    @EnumSource(NotificationKind.class)
    void alwaysCarriesTheReadLink(NotificationKind kind) {
        Message m = TEXT.render(Map.of(), LINK, kind);

        assertThat(m.body()).contains(LINK);
        assertThat(m.readLink()).isEqualTo(LINK);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{{readlink}}", "{{READLINK}}", "{{ readLink}", "{readLink}", "{{read Link}}",
            "{{readLink }} ", "readLink"})
    void refusesBodiesWithoutAProperReadLink(String placeholder) {
        if (placeholder.equals("{{readLink }} ")) {
            assertThat(new TemplateText("s", placeholder).body()).isEqualTo("{{readLink }}");
            return;
        }
        assertThatThrownBy(() -> new TemplateText("s", "Body " + placeholder))
                .isInstanceOf(NotificationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{{password}}", "{{env}}", "{{tenantId}}", "{{recipientEmail}}", "{{token}}",
            "{{ secret }}"})
    void refusesUnknownPlaceholders(String placeholder) {
        assertThatThrownBy(() -> new TemplateText("s", placeholder + " {{readLink}}"))
                .isInstanceOf(NotificationException.class);
        assertThatThrownBy(() -> new TemplateText("s " + placeholder, "{{readLink}}"))
                .isInstanceOf(NotificationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"line\nbreak", "line\r\nbreak", "  ", ""})
    void refusesSubjectsThatAreNotOneLine(String subject) {
        assertThatThrownBy(() -> new TemplateText(subject, "{{readLink}}")).isInstanceOf(NotificationException.class);
    }

    @Test
    void refusesOversizedTexts() {
        assertThatThrownBy(() -> new TemplateText("s".repeat(201), "{{readLink}}"))
                .isInstanceOf(NotificationException.class);
        assertThatThrownBy(() -> new TemplateText("s", "b".repeat(10_000) + "{{readLink}}"))
                .isInstanceOf(NotificationException.class);
    }

    @Test
    void rendersBlankValuesAsADash() {
        Message m = TEXT.render(Map.of("reason", " ", "answers", ""), LINK, NotificationKind.INITIAL);

        assertThat(m.body()).startsWith("Answers - were recalled: -");
    }
}
