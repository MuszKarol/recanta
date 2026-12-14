package io.github.muszkarol.recanta.steward.screening;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

class GatewayScreeningModelTest {

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://gateway.test");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final GatewayScreeningModel model = new GatewayScreeningModel(builder.build(), null,
            JsonMapper.builder().build());

    private void reply(String content) {
        server.expect(requestTo("http://gateway.test/api/models/chat"))
                .andExpect(content().json("{\"classification\":\"RESTRICTED\",\"temperature\":0.0}"))
                .andRespond(withSuccess("{\"model\":\"local\",\"content\":" + quote(content) + "}",
                        MediaType.APPLICATION_JSON));
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n") + "\"";
    }

    @Test
    void readsFindingsAndNormalizesTheirTypes() {
        reply("Here: {\"findings\":[{\"type\":\"person\",\"text\":\" Jan Kowalski \"},"
                + "{\"type\":\"<b>\",\"text\":\"x\"},{\"type\":\"EMAIL\",\"text\":\"\"}]}");

        assertThat(model.residualPii("acme", "text")).containsExactly(
                new ScreeningModel.Finding("PERSON", "Jan Kowalski"), new ScreeningModel.Finding("OTHER", "x"));
        server.verify();
    }

    @Test
    void boundsTheSuggestedMetadata() {
        reply("{\"summary\":\"Polityka zwrotów.\",\"keywords\":[\"a\",\"b\",\"a\",\"c\",\"d\",\"e\",\"f\",\"g\",\"h\",\"i\"],"
                + "\"language\":\"PL\",\"classification\":7}");

        ScreeningModel.Metadata m = model.metadata("acme", "text");

        assertThat(m.summary()).isEqualTo("Polityka zwrotów.");
        assertThat(m.keywords()).containsExactly("a", "b", "c", "d", "e", "f", "g", "h");
        assertThat(m.language()).isEqualTo("pl");
        assertThat(m.classification()).isNull();
    }

    @Test
    void anAnswerWithoutFindingsIsAFailure() {
        reply("I cannot help with that.");

        assertThatThrownBy(() -> model.residualPii("acme", "text")).isInstanceOf(ScreeningModel.ModelFailure.class);
    }
}
