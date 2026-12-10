package io.github.muszkarol.recanta.recall.adapter.out.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.recall.domain.RecallException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class NotificationServiceClientTest {

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://notifications");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final NotificationServiceClient client = new NotificationServiceClient(builder.build(),
            tenant -> "notifications");

    @Test
    void rendersTheApprovedTemplate() {
        server.expect(requestTo("http://notifications/api/notification-templates/preview"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"recallType\":\"LEAK\",\"values\":{\"recallId\":\"rcl_1\"}}"))
                .andRespond(withSuccess("{\"subject\":\"Leak rcl_1\",\"body\":\"b\",\"readLink\":\"l\"}",
                        MediaType.APPLICATION_JSON));

        assertThat(client.preview("acme", RecallType.LEAK, Map.of("recallId", "rcl_1")).subject())
                .isEqualTo("Leak rcl_1");
        server.verify();
    }

    @Test
    void aMissingTemplateIsAConflictTheStewardCanFix() {
        server.expect(requestTo("http://notifications/api/notification-templates/preview"))
                .andRespond(withResourceNotFound());

        assertThatThrownBy(() -> client.preview("acme", RecallType.ERROR, Map.of()))
                .isInstanceOfSatisfying(RecallException.class,
                        e -> assertThat(e.code()).isEqualTo(RecallException.Code.CONFLICT));
    }
}
