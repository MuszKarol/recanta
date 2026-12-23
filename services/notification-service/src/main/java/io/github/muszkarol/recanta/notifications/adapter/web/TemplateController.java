package io.github.muszkarol.recanta.notifications.adapter.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.notifications.application.TemplateService;
import io.github.muszkarol.recanta.notifications.domain.Message;
import io.github.muszkarol.recanta.notifications.domain.Template;
import io.github.muszkarol.recanta.notifications.domain.TemplateStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notification-templates")
class TemplateController {

    record DraftRequest(RecallType recallType, String subject, String body) {}

    record PreviewRequest(RecallType recallType, @Nullable String templateId, @Nullable Map<String, String> values) {}

    record TemplateView(String templateId, RecallType recallType, int version, String subject, String body,
            TemplateStatus status, String authorId, Instant createdAt, @Nullable String approverId,
            @Nullable Instant approvedAt) {

        static TemplateView of(Template t) {
            return new TemplateView(t.templateId(), t.recallType(), t.version(), t.text().subject(), t.text().body(),
                    t.status(), t.authorId(), t.createdAt(), t.approverId(), t.approvedAt());
        }
    }

    private final TemplateService templates;

    TemplateController(TemplateService templates) {
        this.templates = templates;
    }

    @GetMapping
    List<TemplateView> list(@AuthenticationPrincipal Jwt jwt) {
        return templates.list(CallerContext.from(jwt)).stream().map(TemplateView::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TemplateView draft(@AuthenticationPrincipal Jwt jwt, @RequestBody DraftRequest request) {
        return TemplateView.of(templates.draft(CallerContext.from(jwt), request.recallType(), request.subject(),
                request.body()));
    }

    @PostMapping("/{templateId}/approve")
    TemplateView approve(@AuthenticationPrincipal Jwt jwt, @PathVariable String templateId) {
        return TemplateView.of(templates.approve(CallerContext.from(jwt), templateId));
    }

    @PostMapping("/preview")
    Message preview(@AuthenticationPrincipal Jwt jwt, @RequestBody PreviewRequest request) {
        return templates.preview(CallerContext.from(jwt), request.recallType(), request.templateId(),
                request.values() == null ? Map.of() : request.values());
    }
}
