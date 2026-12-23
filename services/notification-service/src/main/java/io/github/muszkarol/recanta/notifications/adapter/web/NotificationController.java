package io.github.muszkarol.recanta.notifications.adapter.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.notifications.application.DispatchQueries;
import io.github.muszkarol.recanta.notifications.application.ReadReceipts;
import io.github.muszkarol.recanta.notifications.domain.Dispatch;
import io.github.muszkarol.recanta.notifications.domain.DispatchStatus;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class NotificationController {

    /** Template values stay out: they repeat the recall reason. */
    record DispatchView(String notificationId, String recipientId, NotificationKind kind, DispatchStatus status,
            @Nullable NotificationChannel channel, int attempts, @Nullable String lastError, Instant createdAt,
            @Nullable Instant completedAt) {

        static DispatchView of(Dispatch d) {
            return new DispatchView(d.notificationId(), d.recipientId(), d.kind(), d.status(), d.channel(),
                    d.attempts(), d.lastError(), d.createdAt(), d.completedAt());
        }
    }

    private final DispatchQueries dispatches;
    private final ReadReceipts reads;

    NotificationController(DispatchQueries dispatches, ReadReceipts reads) {
        this.dispatches = dispatches;
        this.reads = reads;
    }

    @GetMapping("/api/notifications")
    List<DispatchView> forRecall(@AuthenticationPrincipal Jwt jwt, @RequestParam String recallId) {
        return dispatches.forRecall(CallerContext.from(jwt), recallId).stream().map(DispatchView::of).toList();
    }

    /** Target of the link in every message; the signed token replaces a login. */
    @GetMapping(path = "/api/notifications/{notificationId}/read", produces = MediaType.TEXT_PLAIN_VALUE)
    ResponseEntity<String> confirm(@PathVariable String notificationId, @RequestParam String token) {
        if (!reads.confirm(notificationId, token)) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok("Thank you. Your confirmation has been recorded.");
    }
}
