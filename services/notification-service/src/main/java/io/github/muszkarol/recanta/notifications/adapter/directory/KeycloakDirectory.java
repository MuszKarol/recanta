package io.github.muszkarol.recanta.notifications.adapter.directory;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.notifications.application.NotificationPorts;
import io.github.muszkarol.recanta.notifications.domain.Contact;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Reads a person from the Keycloak admin API. Optional user attributes: {@code slack_user_id} and
 * {@code notification_channel} (EMAIL, SLACK or TEAMS).
 */
public class KeycloakDirectory implements NotificationPorts.Directory {

    static final String SLACK_ATTRIBUTE = "slack_user_id";
    static final String CHANNEL_ATTRIBUTE = "notification_channel";

    record User(String id, @Nullable String email, @Nullable Boolean emailVerified,
            @Nullable Map<String, List<String>> attributes) {}

    private final RestClient admin;
    private final String realm;

    public KeycloakDirectory(RestClient admin, String realm) {
        this.admin = admin;
        this.realm = realm;
    }

    @Override
    public Optional<Contact> contact(String tenantId, String subjectId) {
        User user;
        try {
            user = admin.get().uri("/admin/realms/{realm}/users/{id}", realm, subjectId).retrieve().body(User.class);
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
                return Optional.empty();
            }
            throw e;
        }
        if (user == null) {
            return Optional.empty();
        }
        String email = user.email() != null && !user.email().isBlank() && Boolean.TRUE.equals(user.emailVerified())
                ? user.email() : null;
        return Optional.of(new Contact(email, attribute(user, SLACK_ATTRIBUTE), channel(user)));
    }

    private static @Nullable NotificationChannel channel(User user) {
        String value = attribute(user, CHANNEL_ATTRIBUTE);
        if (value == null) {
            return null;
        }
        try {
            return NotificationChannel.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static @Nullable String attribute(User user, String name) {
        if (user.attributes() == null) {
            return null;
        }
        List<String> values = user.attributes().get(name);
        return values == null || values.isEmpty() || values.getFirst().isBlank() ? null : values.getFirst().trim();
    }
}
