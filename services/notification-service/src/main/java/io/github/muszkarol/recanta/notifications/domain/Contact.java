package io.github.muszkarol.recanta.notifications.domain;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import org.jspecify.annotations.Nullable;

/**
 * How a person can be reached, from the identity provider.
 *
 * @param email       verified address only
 * @param slackUserId Slack member id, when known; otherwise Slack looks the person up by email
 * @param preferred   the person's own choice, tried first when the tenant allows it
 */
public record Contact(@Nullable String email, @Nullable String slackUserId, @Nullable NotificationChannel preferred) {

    public boolean reachable() {
        return email != null || slackUserId != null;
    }
}
