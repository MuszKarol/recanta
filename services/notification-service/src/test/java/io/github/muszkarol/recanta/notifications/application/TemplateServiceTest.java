package io.github.muszkarol.recanta.notifications.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.notifications.domain.NotificationException;
import io.github.muszkarol.recanta.notifications.domain.NotificationException.Code;
import io.github.muszkarol.recanta.notifications.domain.ReadLinks;
import io.github.muszkarol.recanta.notifications.domain.Template;
import io.github.muszkarol.recanta.notifications.domain.TemplateStatus;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class TemplateServiceTest {

    static final String BODY = "{{reason}}\n{{readLink}}";

    final InMemoryNotificationStore store = new InMemoryNotificationStore();
    final List<AuditEvent> audit = new ArrayList<>();
    final TemplateService service = new TemplateService(store, new ReadLinks("k".repeat(32), "https://r.test"),
            audit::add, Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC));

    static CallerContext person(String id, String... scopes) {
        return new CallerContext("acme", id, null, "console", null, null, null, Set.of(scopes));
    }

    final CallerContext stefan = person("stefan", "recall:read", "recall:write", "recall:approve");
    final CallerContext oskar = person("oskar", "recall:read", "recall:approve");

    @Test
    void approvingANewVersionRetiresTheOldOne() {
        Template v1 = service.draft(stefan, RecallType.ERROR, "v1", BODY);
        service.approve(oskar, v1.templateId());
        Template v2 = service.draft(stefan, RecallType.ERROR, "v2", BODY);
        service.approve(oskar, v2.templateId());

        assertThat(service.list(stefan)).extracting(Template::version, Template::status)
                .containsExactly(org.assertj.core.api.Assertions.tuple(2, TemplateStatus.APPROVED),
                        org.assertj.core.api.Assertions.tuple(1, TemplateStatus.RETIRED));
        assertThat(audit).extracting(AuditEvent::action).containsExactly("notification_template.drafted",
                "notification_template.approved", "notification_template.drafted", "notification_template.approved");
    }

    @Test
    void approvalNeedsTheScopeAndAnotherPerson() {
        Template draft = service.draft(stefan, RecallType.ERROR, "Subject", BODY);

        assertThatThrownBy(() -> service.approve(person("olga", "recall:write"), draft.templateId()))
                .extracting(e -> ((NotificationException) e).code()).isEqualTo(Code.FORBIDDEN);
        assertThatThrownBy(() -> service.approve(stefan, draft.templateId()))
                .extracting(e -> ((NotificationException) e).code()).isEqualTo(Code.FORBIDDEN);
    }

    @Test
    void tenantsDoNotSeeEachOthersTemplates() {
        Template draft = service.draft(stefan, RecallType.ERROR, "Subject", BODY);
        CallerContext globex = new CallerContext("globex", "gina", null, "console", null, null, null,
                Set.of("recall:read", "recall:approve"));

        assertThatThrownBy(() -> service.approve(globex, draft.templateId()))
                .extracting(e -> ((NotificationException) e).code()).isEqualTo(Code.NOT_FOUND);
        assertThat(service.list(globex)).isEmpty();
    }

    @Test
    void previewsTheApprovedTextOrSaysThereIsNone() {
        assertThatThrownBy(() -> service.preview(stefan, RecallType.LEAK, null, Map.of()))
                .extracting(e -> ((NotificationException) e).code()).isEqualTo(Code.NO_APPROVED_TEMPLATE);

        service.approve(oskar, service.draft(stefan, RecallType.LEAK, "Leak {{recallId}}", BODY).templateId());

        assertThat(service.preview(stefan, RecallType.LEAK, null, Map.of("recallId", "rcl_1", "reason", "PII")))
                .satisfies(m -> {
                    assertThat(m.subject()).isEqualTo("Leak rcl_1");
                    assertThat(m.body()).startsWith("PII\nhttps://r.test/api/notifications/ntf_preview/read?token=");
                });
    }
}
