package io.github.muszkarol.recanta.notifications.adapter.channel;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.muszkarol.recanta.notifications.domain.Contact;
import io.github.muszkarol.recanta.notifications.domain.Message;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class SlackSenderTest {

    static final Message MESSAGE = new Message("Recall rcl_1", "Rate <5%> & more", "https://r.test/read?token=x");

    private final RestClient.Builder builder = RestClient.builder().baseUrl("https://slack.test/api")
            .defaultHeader("Authorization", "Bearer xoxb-test");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final SlackSender sender = new SlackSender(builder.build());

    @Test
    void sendsADirectMessageWithAConfirmButton() {
        server.expect(requestTo("https://slack.test/api/chat.postMessage")).andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer xoxb-test"))
                .andExpect(content().json("""
                        {"channel":"U123","text":"Recall rcl_1","blocks":[
                          {"type":"section","text":{"type":"mrkdwn","text":"*Recall rcl_1*\\nRate &lt;5%&gt; &amp; more"}},
                          {"type":"actions","elements":[{"type":"button","url":"https://r.test/read?token=x"}]}]}
                        """))
                .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));

        sender.send("acme", new Contact("anna@acme.test", "U123", null), MESSAGE);
        server.verify();
    }

    @Test
    void findsTheMemberByEmail() {
        server.expect(requestTo("https://slack.test/api/users.lookupByEmail?email=anna@acme.test"))
                .andRespond(withSuccess("{\"ok\":true,\"user\":{\"id\":\"U777\"}}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://slack.test/api/chat.postMessage"))
                .andExpect(content().json("{\"channel\":\"U777\"}"))
                .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));

        sender.send("acme", new Contact("anna@acme.test", null, null), MESSAGE);
        server.verify();
    }

    @Test
    void slackErrorsInTheBodyAreFailures() {
        server.expect(requestTo("https://slack.test/api/chat.postMessage"))
                .andRespond(withSuccess("{\"ok\":false,\"error\":\"channel_not_found\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> sender.send("acme", new Contact(null, "U404", null), MESSAGE))
                .hasMessage("Slack: channel_not_found");
    }
}
