package io.github.muszkarol.recanta.contracts;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.events.RevocationIssued;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class EventJsonRoundTripTest {

    @Test
    void revocationSerializesToTheDocumentedShape() {
        var mapper = JsonMapper.builder().build();
        var event = new RevocationIssued("acme", "rev_01J9Z3", "rcl_01J9Z1", "support-bot", RecallType.LEAK,
                Severity.CRITICAL, "doc_8f2c", List.of("ver_8f2c_3"), List.of("chk_8f2c_3_017", "chk_8f2c_3_018"),
                "ver_8f2c_4", Instant.parse("2026-11-23T09:10:00Z"), Instant.parse("2026-11-23T13:10:00Z"));

        String json = mapper.writeValueAsString(event);

        assertThat(json).contains("\"revocationId\":\"rev_01J9Z3\"", "\"severity\":\"CRITICAL\"",
                "\"ackDeadline\":\"2026-11-23T13:10:00Z\"");
        assertThat(mapper.readValue(json, RevocationIssued.class)).isEqualTo(event);
    }
}
