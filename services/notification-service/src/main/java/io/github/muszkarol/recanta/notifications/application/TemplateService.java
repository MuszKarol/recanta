package io.github.muszkarol.recanta.notifications.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.commons.crypto.ReadLinks;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.notifications.domain.Message;
import io.github.muszkarol.recanta.notifications.domain.NotificationException.Code;
import io.github.muszkarol.recanta.notifications.domain.NotificationException;
import io.github.muszkarol.recanta.notifications.domain.Template;
import io.github.muszkarol.recanta.notifications.domain.TemplateText;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.annotation.Transactional;

/** Stewards write notification texts; another steward approves them before any message uses them. */
@Transactional
public class TemplateService {

    public static final String READ_SCOPE = "recall:read";
    public static final String WRITE_SCOPE = "recall:write";
    public static final String APPROVE_SCOPE = "recall:approve";

    private static final String PREVIEW_ID = "ntf_preview";

    private final NotificationPorts.TemplateStore templates;
    private final ReadLinks links;
    private final AuditClient audit;
    private final Clock clock;

    public TemplateService(NotificationPorts.TemplateStore templates, ReadLinks links, AuditClient audit,
            Clock clock) {
        this.templates = templates;
        this.links = links;
        this.audit = audit;
        this.clock = clock;
    }

    public Template draft(CallerContext caller, RecallType type, String subject, String body) {
        require(caller, WRITE_SCOPE);
        TemplateText text = new TemplateText(subject, body);
        Instant now = clock.instant();
        Template t = Template.draft(Ids.newId("tpl", now), caller.tenantId(), type,
                templates.nextVersion(caller.tenantId(), type), text, caller.subjectId(), now);
        templates.save(t);
        record(caller, "notification_template.drafted", t, now);
        return t;
    }

    public Template approve(CallerContext caller, String templateId) {
        require(caller, APPROVE_SCOPE);
        Template draft = load(caller, templateId);
        Instant now = clock.instant();
        Template approved = draft.approve(caller.subjectId(), now);
        templates.approved(caller.tenantId(), draft.recallType()).ifPresent(old -> templates.save(old.retire()));
        templates.save(approved);
        record(caller, "notification_template.approved", approved, now);
        return approved;
    }

    @Transactional(readOnly = true)
    public List<Template> list(CallerContext caller) {
        require(caller, READ_SCOPE);
        return templates.list(caller.tenantId());
    }

    /** Renders a draft by id, or the approved text for the type, with the values a recall would send. */
    @Transactional(readOnly = true)
    public Message preview(CallerContext caller, RecallType type, @Nullable String templateId,
            Map<String, String> values) {
        require(caller, READ_SCOPE);
        Template t = templateId != null ? load(caller, templateId)
                : templates.approved(caller.tenantId(), type).orElseThrow(() -> new NotificationException(
                        Code.NO_APPROVED_TEMPLATE, "No approved template for " + type));
        return t.text().render(values, links.link(PREVIEW_ID), NotificationKind.INITIAL);
    }

    private Template load(CallerContext caller, String templateId) {
        return templates.find(caller.tenantId(), templateId)
                .orElseThrow(() -> new NotificationException(Code.NOT_FOUND, "Unknown template " + templateId));
    }

    private static void require(CallerContext caller, String scope) {
        if (!caller.hasScope(scope)) {
            throw new NotificationException(Code.FORBIDDEN, "Missing scope " + scope);
        }
    }

    private void record(CallerContext caller, String action, Template t, Instant now) {
        audit.record(new AuditEvent(now, caller.tenantId(), caller.actorType(), caller.subjectId(), action,
                "notification_template", t.templateId(), "OK", null,
                Map.of("recallType", t.recallType().name(), "version", Integer.toString(t.version()))));
    }
}
