package io.github.muszkarol.recanta.commons.events;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.events.DocumentApproved;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class EventCodecTest {

    @Test
    void roundTripsTypedPayload() {
        var codec = new EventCodec(JsonMapper.builder().build());
        var at = Instant.parse("2026-11-23T09:00:00Z");
        var envelope = EventEnvelope.of("document.approved", "acme", "trace-1",
                new DocumentApproved("acme", "spc_1", "doc_1", "ver_1", null, true, at, 1, "s3://anon/ver_1.txt", "Pricing"), at);

        EventEnvelope<DocumentApproved> decoded = codec.decode(codec.encode(envelope), DocumentApproved.class);

        assertThat(decoded).isEqualTo(envelope);
        assertThat(decoded.payload().automatic()).isTrue();
    }
}
