package io.github.muszkarol.recanta.recall.adapter.out.notify;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.recall.application.NotificationTemplates;
import io.github.muszkarol.recanta.recall.application.port.out.TemplatePreviews;
import io.github.muszkarol.recanta.recall.domain.RecallException;
import java.util.Map;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Asks notification-service to render its approved template, with a client credentials token per tenant. */
public class NotificationServiceClient implements TemplatePreviews {

    record PreviewRequest(RecallType recallType, Map<String, String> values) {}

    record Preview(String subject, String body) {}

    private final RestClient http;
    private final Function<String, String> registrationForTenant;

    public NotificationServiceClient(RestClient http, Function<String, String> registrationForTenant) {
        this.http = http;
        this.registrationForTenant = registrationForTenant;
    }

    @Override
    public NotificationTemplates.Message preview(String tenantId, RecallType type, Map<String, String> values) {
        try {
            Preview p = http.post().uri("/api/notification-templates/preview")
                    .attributes(RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                            registrationForTenant.apply(tenantId)))
                    .body(new PreviewRequest(type, values)).retrieve().body(Preview.class);
            if (p == null) {
                throw new IllegalStateException("Empty preview from notification-service");
            }
            return new NotificationTemplates.Message(p.subject(), p.body());
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
                throw new RecallException(RecallException.Code.CONFLICT,
                        "No approved notification template for " + type + "; a steward has to approve one first", e);
            }
            throw e;
        }
    }
}
