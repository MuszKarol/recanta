package io.github.muszkarol.recanta.revocations.adapter.web;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.revocations.application.DeliveryQueries;
import io.github.muszkarol.recanta.revocations.application.WebhookSecrets;
import io.github.muszkarol.recanta.revocations.domain.Delivery;
import io.github.muszkarol.recanta.revocations.domain.DeliveryStatus;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/agents/{agentId}/webhook")
class WebhookController {

    record DeliveryView(String deliveryId, String revocationId, String url, DeliveryStatus status, int attempts,
            Instant nextAttemptAt, @Nullable Integer lastStatusCode, @Nullable String lastError, Instant createdAt,
            @Nullable Instant completedAt) {

        static DeliveryView of(Delivery d) {
            return new DeliveryView(d.deliveryId(), d.revocationId(), d.url().toString(), d.status(), d.attempts(),
                    d.nextAttemptAt(), d.lastStatusCode(), d.lastError(), d.createdAt(), d.completedAt());
        }
    }

    private final WebhookSecrets secrets;
    private final DeliveryQueries deliveries;

    WebhookController(WebhookSecrets secrets, DeliveryQueries deliveries) {
        this.secrets = secrets;
        this.deliveries = deliveries;
    }

    /** Issues a new signing secret; it is shown only in this response. */
    @PostMapping("/secret")
    ResponseEntity<WebhookSecrets.IssuedSecret> rotate(@AuthenticationPrincipal Jwt jwt, @PathVariable String agentId) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(secrets.rotate(CallerContext.from(jwt), agentId));
    }

    @GetMapping("/deliveries")
    List<DeliveryView> deliveries(@AuthenticationPrincipal Jwt jwt, @PathVariable String agentId) {
        return deliveries.recent(CallerContext.from(jwt), agentId).stream().map(DeliveryView::of).toList();
    }
}
