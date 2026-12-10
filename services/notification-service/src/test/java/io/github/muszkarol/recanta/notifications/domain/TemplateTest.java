package io.github.muszkarol.recanta.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class TemplateTest {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    private final Template draft = Template.draft("tpl_1", "acme", RecallType.ERROR, 1, TemplateTextTest.TEXT,
            "stefan", T0);

    @Test
    void anotherPersonApproves() {
        Template approved = draft.approve("oskar", T0.plusSeconds(60));

        assertThat(approved.status()).isEqualTo(TemplateStatus.APPROVED);
        assertThat(approved.approverId()).isEqualTo("oskar");
        assertThat(approved.retire().status()).isEqualTo(TemplateStatus.RETIRED);
    }

    @Test
    void theAuthorCannotApprove() {
        assertThatThrownBy(() -> draft.approve("stefan", T0)).isInstanceOf(NotificationException.class)
                .extracting(e -> ((NotificationException) e).code()).isEqualTo(NotificationException.Code.FORBIDDEN);
    }

    @Test
    void onlyDraftsAreApproved() {
        Template approved = draft.approve("oskar", T0);

        assertThatThrownBy(() -> approved.approve("dora", T0)).isInstanceOf(NotificationException.class)
                .extracting(e -> ((NotificationException) e).code()).isEqualTo(NotificationException.Code.CONFLICT);
    }
}
