package io.github.muszkarol.recanta.notifications.adapter.channel;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.notifications.application.NotificationPorts;
import io.github.muszkarol.recanta.notifications.domain.Contact;
import io.github.muszkarol.recanta.notifications.domain.Message;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Adaptive Card posted to the tenant's Teams workflow webhook. The workflow must deliver the card to the person in
 * {@code recipient} as a one-to-one chat: a channel would show one person's notification to everyone in it.
 */
public class TeamsSender implements NotificationPorts.ChannelSender {

    private final RestClient http;
    private final Function<String, @Nullable URI> webhookForTenant;

    public TeamsSender(RestClient http, Function<String, @Nullable URI> webhookForTenant) {
        this.http = http;
        this.webhookForTenant = webhookForTenant;
    }

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.TEAMS;
    }

    @Override
    public void send(String tenantId, Contact contact, Message message) {
        URI webhook = webhookForTenant.apply(tenantId);
        if (webhook == null) {
            throw new IllegalStateException("No Teams webhook for tenant " + tenantId);
        }
        if (contact.email() == null) {
            throw new IllegalStateException("No email for the Teams recipient");
        }
        http.post().uri(webhook).contentType(MediaType.APPLICATION_JSON).body(card(contact.email(), message))
                .retrieve().toBodilessEntity();
    }

    static Map<String, Object> card(String email, Message message) {
        Map<String, Object> content = Map.of(
                "$schema", "http://adaptivecards.io/schemas/adaptive-card.json",
                "type", "AdaptiveCard",
                "version", "1.4",
                "body", List.of(
                        Map.of("type", "TextBlock", "text", message.subject(), "weight", "Bolder", "wrap", true),
                        Map.of("type", "TextBlock", "text", message.body(), "wrap", true)),
                "actions", List.of(Map.of("type", "Action.OpenUrl", "title", "Confirm reading",
                        "url", message.readLink())));
        return Map.of(
                "type", "message",
                "recipient", email,
                "attachments", List.of(Map.of(
                        "contentType", "application/vnd.microsoft.card.adaptive",
                        "content", content)));
    }
}
