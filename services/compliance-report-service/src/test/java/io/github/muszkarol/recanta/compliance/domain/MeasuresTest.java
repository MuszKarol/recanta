package io.github.muszkarol.recanta.compliance.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MeasuresTest {

    static final Instant T0 = Instant.parse("2026-12-01T08:00:00Z");

    static TimelineEntry entry(String id, TimelineKind kind, int minutes, String actor, Map<String, String> details) {
        return new TimelineEntry(id, "acme", "rcl_1", null, kind, T0.plusSeconds(minutes * 60L), actor, details);
    }

    @Test
    void summarizesTheTimelineIntoOneLinePerStep() {
        List<TimelineEntry> timeline = List.of(
                entry("e9", TimelineKind.NOTIFICATION_READ, 90, "anna", Map.of("party", "anna")),
                entry("e1", TimelineKind.RECALL_OPENED, 0, "stefan", Map.of("reason", "PESEL numbers in FAQ")),
                entry("e2", TimelineKind.RECALL_APPROVED, 10, "dana", Map.of()),
                entry("e3", TimelineKind.KNOWLEDGE_CONTAINED, 11, "recall-workflow", Map.of("chunks", "3",
                        "versions", "1", "freezeSpaces", "true", "spaceIds", "spc_hr")),
                entry("e4", TimelineKind.REVOCATION_ISSUED, 12, "recall-workflow", Map.of("party", "agt_a",
                        "ackDeadline", "2026-12-01T12:12:00Z")),
                entry("e5", TimelineKind.REVOCATION_ISSUED, 12, "recall-workflow", Map.of("party", "agt_b",
                        "ackDeadline", "2026-12-01T12:12:00Z")),
                entry("e6", TimelineKind.REVOCATION_ACKED, 30, "agt_a", Map.of("party", "agt_a", "removed", "3")),
                entry("e7", TimelineKind.NOTIFICATION_SENT, 40, "recall-workflow", Map.of("party", "anna",
                        "channel", "EMAIL")),
                entry("e8", TimelineKind.NOTIFICATION_SENT, 41, "recall-workflow", Map.of("party", "piotr",
                        "channel", "SLACK")));

        List<String> lines = Measures.of(timeline).stream().map(Measure::description).toList();

        assertThat(lines).containsExactly(
                "Recall opened by stefan: PESEL numbers in FAQ",
                "Recall approved by dana",
                "Retrieval blocked for 3 chunks in 1 document versions; spaces spc_hr frozen",
                "Revocation sent to 2 agents, removal required by 2026-12-01T12:12:00Z",
                "1 of 2 agents confirmed removal of 3 chunks",
                "Notified 2 recipients of answers built on the data (EMAIL, SLACK)",
                "1 of 2 recipients confirmed reading the notification");
        assertThat(Measures.of(timeline).getFirst().at()).isEqualTo(T0);
    }

    @Test
    void aMalformedRemovalCountDoesNotBreakTheReport() {
        List<TimelineEntry> timeline = List.of(
                entry("e1", TimelineKind.REVOCATION_ISSUED, 0, "recall-workflow", Map.of("party", "agt_a")),
                entry("e4", TimelineKind.REVOCATION_ISSUED, 0, "recall-workflow", Map.of("party", "agt_b")),
                entry("e2", TimelineKind.REVOCATION_ACKED, 5, "agt_a", Map.of("party", "agt_a", "removed", "many")),
                entry("e3", TimelineKind.REVOCATION_ACKED, 6, "agt_b", Map.of("party", "agt_b", "removed", " 4 ")));

        assertThat(Measures.of(timeline).stream().map(Measure::description))
                .contains("2 of 2 agents confirmed removal of 4 chunks");
    }

    @Test
    void anEmptyTimelineHasNoMeasures() {
        assertThat(Measures.of(List.of())).isEmpty();
    }
}
