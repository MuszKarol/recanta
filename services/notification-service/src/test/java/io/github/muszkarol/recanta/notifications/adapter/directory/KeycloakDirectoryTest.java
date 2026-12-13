package io.github.muszkarol.recanta.notifications.adapter.directory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.notifications.domain.Contact;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class KeycloakDirectoryTest {

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://keycloak");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final KeycloakDirectory directory = new KeycloakDirectory(builder.build(), "recanta");

    @Test
    void readsEmailSlackIdAndPreference() {
        server.expect(requestTo("http://keycloak/admin/realms/recanta/users/anna")).andRespond(withSuccess("""
                {"id":"anna","email":"anna@acme.test","emailVerified":true,
                 "attributes":{"slack_user_id":["U123"],"notification_channel":["slack"]}}
                """, MediaType.APPLICATION_JSON));

        assertThat(directory.contact("acme", "anna"))
                .contains(new Contact("anna@acme.test", "U123", NotificationChannel.SLACK));
    }

    @Test
    void ignoresUnverifiedEmailsAndUnknownChannels() {
        server.expect(requestTo("http://keycloak/admin/realms/recanta/users/bob")).andRespond(withSuccess("""
                {"id":"bob","email":"bob@acme.test","emailVerified":false,
                 "attributes":{"notification_channel":["pigeon"]}}
                """, MediaType.APPLICATION_JSON));

        assertThat(directory.contact("acme", "bob")).contains(new Contact(null, null, null));
    }

    @Test
    void anUnknownPersonHasNoContact() {
        server.expect(requestTo("http://keycloak/admin/realms/recanta/users/ghost")).andRespond(withResourceNotFound());

        assertThat(directory.contact("acme", "ghost")).isEmpty();
    }
}
