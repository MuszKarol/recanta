package io.github.muszkarol.recanta.notifications.domain;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Channels to try for one person, in order: the person's preference, then the tenant's order. */
public final class ChannelChoice {

    private ChannelChoice() {}

    public static List<NotificationChannel> order(Contact contact, List<NotificationChannel> tenantOrder,
            Set<NotificationChannel> available) {
        List<NotificationChannel> out = new ArrayList<>();
        if (contact.preferred() != null && tenantOrder.contains(contact.preferred())) {
            out.add(contact.preferred());
        }
        tenantOrder.stream().filter(c -> !out.contains(c)).forEach(out::add);
        out.removeIf(c -> !available.contains(c) || !canReach(contact, c));
        return List.copyOf(out);
    }

    /** Slack finds a member by id or email; Teams mentions the person by email. */
    private static boolean canReach(Contact contact, NotificationChannel channel) {
        return switch (channel) {
            case EMAIL, TEAMS -> contact.email() != null;
            case SLACK -> contact.slackUserId() != null || contact.email() != null;
        };
    }
}
