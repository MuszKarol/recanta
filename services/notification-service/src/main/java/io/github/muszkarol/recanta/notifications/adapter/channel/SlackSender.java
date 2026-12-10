package io.github.muszkarol.recanta.notifications.adapter.channel;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.notifications.application.NotificationPorts;
import io.github.muszkarol.recanta.notifications.domain.Contact;
import io.github.muszkarol.recanta.notifications.domain.Message;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

/**
 * Direct message from the Recanta Slack app ({@code chat.postMessage} to the member id). Slack answers 200 with
 * {@code ok: false} on errors, so the body decides the outcome.
 */
public class SlackSender implements NotificationPorts.ChannelSender {

    record Reply(boolean ok, @Nullable String error, @Nullable SlackUser user) {}

    record SlackUser(String id) {}

    private final RestClient http;

    /** @param http base URL {@code https://slack.com/api} with the bot token as bearer */
    public SlackSender(RestClient http) {
        this.http = http;
    }

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.SLACK;
    }

    @Override
    public void send(String tenantId, Contact contact, Message message) {
        String member = contact.slackUserId() != null ? contact.slackUserId() : lookup(contact.email());
        String text = "*" + escape(message.subject()) + "*\n" + escape(message.body());
        Map<String, Object> body = Map.of(
                "channel", member,
                "text", message.subject(),
                "unfurl_links", false,
                "blocks", List.of(
                        Map.of("type", "section", "text", Map.of("type", "mrkdwn", "text", text)),
                        Map.of("type", "actions", "elements", List.of(Map.of(
                                "type", "button", "style", "primary", "url", message.readLink(),
                                "text", Map.of("type", "plain_text", "text", "Confirm reading"))))));
        check(http.post().uri("/chat.postMessage").contentType(MediaType.APPLICATION_JSON).body(body).retrieve()
                .body(Reply.class));
    }

    private String lookup(@Nullable String email) {
        if (email == null) {
            throw new IllegalStateException("No Slack member id or email");
        }
        Reply reply = check(http.get().uri(b -> b.path("/users.lookupByEmail").queryParam("email", email).build())
                .retrieve().body(Reply.class));
        if (reply.user() == null) {
            throw new IllegalStateException("Slack returned no user");
        }
        return reply.user().id();
    }

    private static Reply check(@Nullable Reply reply) {
        if (reply == null || !reply.ok()) {
            throw new IllegalStateException("Slack: " + (reply == null ? "empty reply" : reply.error()));
        }
        return reply;
    }

    static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
