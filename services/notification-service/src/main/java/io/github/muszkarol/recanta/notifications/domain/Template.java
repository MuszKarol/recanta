package io.github.muszkarol.recanta.notifications.domain;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.notifications.domain.NotificationException.Code;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** One version of the notification text for a recall type in a tenant. */
public record Template(
        String templateId,
        String tenantId,
        RecallType recallType,
        int version,
        TemplateText text,
        TemplateStatus status,
        String authorId,
        Instant createdAt,
        @Nullable String approverId,
        @Nullable Instant approvedAt) {

    public static Template draft(String templateId, String tenantId, RecallType type, int version, TemplateText text,
            String authorId, Instant now) {
        return new Template(templateId, tenantId, type, version, text, TemplateStatus.DRAFT, authorId, now, null,
                null);
    }

    /** Four eyes: the author cannot approve their own text. */
    public Template approve(String approverId, Instant now) {
        if (status != TemplateStatus.DRAFT) {
            throw new NotificationException(Code.CONFLICT, "Template " + templateId + " is " + status);
        }
        if (approverId.equals(authorId)) {
            throw new NotificationException(Code.FORBIDDEN, "The author cannot approve their own template");
        }
        return new Template(templateId, tenantId, recallType, version, text, TemplateStatus.APPROVED, authorId,
                createdAt, approverId, now);
    }

    public Template retire() {
        return new Template(templateId, tenantId, recallType, version, text, TemplateStatus.RETIRED, authorId,
                createdAt, approverId, approvedAt);
    }
}
