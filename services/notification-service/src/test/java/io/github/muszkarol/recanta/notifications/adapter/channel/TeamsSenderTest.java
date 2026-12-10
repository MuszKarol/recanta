package io.github.muszkarol.recanta.notifications.adapter.channel;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.muszkarol.recanta.notifications.domain.Contact;
import java.net.URI;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

class TeamsSenderTest {

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final TeamsSender sender = new TeamsSender(builder.build(),
            Map.of("acme", URI.create("https://teams.test/workflows/acme"))::get);

    @Test
    void postsAnAdaptiveCardForThePerson() {
        server.expect(requestTo("https://teams.test/workflows/acme")).andExpect(content().json("""
                {"type":"message","recipient":"anna@acme.test","attachments":[{
                  "contentType":"application/vnd.microsoft.card.adaptive",
                  "content":{"type":"AdaptiveCard","body":[{"text":"Recall rcl_1"},{"text":"Rate <5%> & more"}],
                             "actions":[{"type":"Action.OpenUrl","url":"https://r.test/read?token=x"}]}}]}
                """)).andRespond(withSuccess());

        sender.send("acme", new Contact("anna@acme.test", null, null), SlackSenderTest.MESSAGE);
        server.verify();
    }

    @Test
    void failsWithoutAWebhookOrOnAnError() {
        assertThatThrownBy(() -> sender.send("globex", new Contact("g@globex.test", null, null),
                SlackSenderTest.MESSAGE)).hasMessageContaining("No Teams webhook");

        server.expect(requestTo("https://teams.test/workflows/acme")).andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        assertThatThrownBy(() -> sender.send("acme", new Contact("anna@acme.test", null, null),
                SlackSenderTest.MESSAGE)).isInstanceOf(RestClientException.class);
    }
}
