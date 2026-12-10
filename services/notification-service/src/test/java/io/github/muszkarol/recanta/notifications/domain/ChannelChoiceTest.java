package io.github.muszkarol.recanta.notifications.domain;

import static io.github.muszkarol.recanta.contracts.model.NotificationChannel.EMAIL;
import static io.github.muszkarol.recanta.contracts.model.NotificationChannel.SLACK;
import static io.github.muszkarol.recanta.contracts.model.NotificationChannel.TEAMS;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ChannelChoiceTest {

    private static final Set<NotificationChannel> ALL = Set.of(EMAIL, SLACK, TEAMS);

    @Test
    void thePersonsPreferenceComesFirst() {
        assertThat(ChannelChoice.order(new Contact("anna@acme.test", null, TEAMS), List.of(SLACK, TEAMS, EMAIL), ALL))
                .containsExactly(TEAMS, SLACK, EMAIL);
    }

    @Test
    void aPreferenceTheTenantDisallowsIsIgnored() {
        assertThat(ChannelChoice.order(new Contact("anna@acme.test", null, SLACK), List.of(EMAIL), ALL))
                .containsExactly(EMAIL);
    }

    @Test
    void skipsChannelsThatAreNotConfiguredOrCannotReachThePerson() {
        assertThat(ChannelChoice.order(new Contact(null, "U123", null), List.of(TEAMS, SLACK, EMAIL), ALL))
                .containsExactly(SLACK);
        assertThat(ChannelChoice.order(new Contact("anna@acme.test", null, null), List.of(SLACK, EMAIL),
                Set.of(EMAIL))).containsExactly(EMAIL);
    }
}
