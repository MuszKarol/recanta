package io.github.muszkarol.recanta.recall.adapter.in.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.recall.application.NotificationTemplates;
import io.github.muszkarol.recanta.recall.application.RecallService;
import io.github.muszkarol.recanta.recall.application.port.in.OpenRecall;
import io.github.muszkarol.recanta.recall.application.port.out.ImpactClient;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/recalls")
class RecallController {

    record ReasonRequest(String reason) {}

    private final RecallService recalls;

    RecallController(RecallService recalls) {
        this.recalls = recalls;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    Recall open(@AuthenticationPrincipal Jwt jwt, @RequestBody OpenRecall request) {
        return recalls.open(CallerContext.from(jwt), request);
    }

    @GetMapping
    List<Recall> list(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) @Nullable RecallStatus status,
            @RequestParam(defaultValue = "50") int limit) {
        return recalls.list(CallerContext.from(jwt), status, limit);
    }

    @GetMapping("/{recallId}")
    Recall get(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId) {
        return recalls.get(CallerContext.from(jwt), recallId);
    }

    @GetMapping("/{recallId}/impact")
    ImpactClient.Impact impact(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId) {
        return recalls.impact(CallerContext.from(jwt), recallId);
    }

    @GetMapping("/{recallId}/impact/exposures")
    ImpactClient.ExposurePage exposures(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId,
            @RequestParam(required = false) @Nullable ExposureLevel minLevel,
            @RequestParam(required = false) @Nullable String type,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "100") int size) {
        return recalls.exposures(CallerContext.from(jwt), recallId, minLevel, type, page, size);
    }

    @PostMapping("/{recallId}/approve")
    Recall approve(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId) {
        return recalls.approve(CallerContext.from(jwt), recallId);
    }

    @PostMapping("/{recallId}/reject")
    Recall reject(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId,
            @RequestBody ReasonRequest request) {
        return recalls.reject(CallerContext.from(jwt), recallId, request.reason());
    }

    @PostMapping("/{recallId}/cancel")
    Recall cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId,
            @RequestBody ReasonRequest request) {
        return recalls.cancel(CallerContext.from(jwt), recallId, request.reason());
    }

    @GetMapping("/{recallId}/notifications")
    List<Notification> notifications(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId) {
        return recalls.notifications(CallerContext.from(jwt), recallId);
    }

    @GetMapping("/{recallId}/notifications/sample")
    NotificationTemplates.Message sample(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId) {
        return recalls.sample(CallerContext.from(jwt), recallId);
    }

    @PostMapping("/{recallId}/notifications/approve")
    Recall approveNotifications(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId) {
        return recalls.approveNotifications(CallerContext.from(jwt), recallId);
    }

    @PostMapping("/{recallId}/close")
    Recall close(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId,
            @RequestBody ReasonRequest request) {
        return recalls.close(CallerContext.from(jwt), recallId, request.reason());
    }

    @GetMapping("/{recallId}/revocations")
    List<Revocation> revocations(@AuthenticationPrincipal Jwt jwt, @PathVariable String recallId) {
        return recalls.revocations(CallerContext.from(jwt), recallId);
    }
}
