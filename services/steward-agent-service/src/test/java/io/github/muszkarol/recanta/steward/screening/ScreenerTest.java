package io.github.muszkarol.recanta.steward.screening;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.DocumentScreened;
import io.github.muszkarol.recanta.contracts.model.PiiSpan;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionOperations;

class ScreenerTest {

    static final Instant T0 = Instant.parse("2026-12-14T10:00:00Z");
    static final String TEXT = "Umowę podpisał [PERSON:k7f2] w imieniu firmy. Kontakt: Jan Kowalski, tel. 601 222 333. "
            + "Jan Kowalski odpowiada za zwroty.";

    String stored = TEXT;
    boolean storageDown;
    boolean piiDown;
    boolean metadataDown;
    final List<String> windows = new ArrayList<>();
    final List<EventEnvelope<?>> events = new ArrayList<>();
    final List<AuditEvent> audit = new ArrayList<>();

    final ObjectStorage storage = new ObjectStorage() {
        @Override
        public URI put(String bucket, String key, byte[] content, String contentType) {
            throw new UnsupportedOperationException();
        }

        @Override
        public byte[] get(URI uri) {
            if (storageDown) {
                throw new IllegalStateException("MinIO down");
            }
            return stored.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public void delete(URI uri) {
            throw new UnsupportedOperationException();
        }
    };

    final ScreeningModel model = new ScreeningModel() {
        @Override
        public List<Finding> residualPii(String tenantId, String text) {
            if (piiDown) {
                throw new ModelFailure("down", null);
            }
            windows.add(text);
            return List.of(new Finding("PERSON", "Jan Kowalski"), new Finding("PHONE", "601 222 333"),
                    new Finding("PERSON", "k7f2"), new Finding("PERSON", "Anna Nowak"));
        }

        @Override
        public Metadata metadata(String tenantId, String text) {
            if (metadataDown) {
                throw new ModelFailure("down", null);
            }
            return new Metadata("Umowa i kontakt w sprawie zwrotów.", List.of("umowa", "zwroty"), "pl", 3);
        }
    };

    Screener screener(int windowChars, int maxWindows) {
        return new Screener(storage, model, (topic, event) -> events.add(event), audit::add,
                TransactionOperations.withoutTransaction(), new Screener.Settings(windowChars, maxWindows, 0, 0), Clock.fixed(T0, ZoneOffset.UTC));
    }

    static DocumentPiiProcessed processed() {
        return new DocumentPiiProcessed("acme", "doc_1", "ver_1", "s3://recanta-anonymized/acme/doc_1/ver_1.txt",
                Map.of("PERSON", 1), 1, 2, T0);
    }

    @Test
    void keepsOnlyFindingsThatStandOutsidePseudonymsAndSuggestsMetadata() {
        DocumentScreened r = screener(0, 0).on(processed());

        assertThat(r.screened()).isTrue();
        assertThat(r.residualPii()).containsOnly(Map.entry("PERSON", 2), Map.entry("PHONE", 1));
        int first = TEXT.indexOf("Jan Kowalski");
        assertThat(r.residualSpans()).first().isEqualTo(new PiiSpan(first, first + 12, "PERSON"));
        assertThat(r.suspiciousInstructions()).isEqualTo(2);
        assertThat(r.summary()).isEqualTo("Umowa i kontakt w sprawie zwrotów.");
        assertThat(r.keywords()).containsExactly("umowa", "zwroty");
        assertThat(r.suggestedClassification()).isEqualTo(3);
        assertThat(events).singleElement().extracting(EventEnvelope::payload).isEqualTo(r);
        assertThat(audit).singleElement().satisfies(a -> {
            assertThat(a.action()).isEqualTo("document.screened");
            assertThat(a.attributes()).containsEntry("pii.PERSON", "2").doesNotContainValue("Jan Kowalski");
        });
    }

    @Test
    void readsLongTextsInOverlappingWindowsWithoutCountingTwice() {
        DocumentScreened r = screener(60, 10).on(processed());

        assertThat(windows).hasSizeGreaterThan(1);
        assertThat(r.screened()).isTrue();
        assertThat(r.residualPii()).containsEntry("PERSON", 2);
    }

    @Test
    void aTextLongerThanTheWindowsAllowIsScreenedInPartForAHuman() {
        stored = TEXT.repeat(5);

        DocumentScreened r = screener(60, 2).on(processed());

        assertThat(windows).hasSize(2);
        assertThat(r.screened()).isFalse();
        assertThat(r.note()).startsWith("Only the first 2 of");
    }

    @Test
    void aFailedPassStillAnswersSoTheVersionGoesToAHuman() {
        piiDown = true;

        DocumentScreened r = screener(0, 0).on(processed());

        assertThat(r.screened()).isFalse();
        assertThat(r.note()).isEqualTo("Second PII pass failed: down");
        assertThat(audit).singleElement().extracting(AuditEvent::decision).isEqualTo("INCOMPLETE");
    }

    @Test
    void missingMetadataDoesNotHoldTheVersionBack() {
        metadataDown = true;

        DocumentScreened r = screener(0, 0).on(processed());

        assertThat(r.screened()).isTrue();
        assertThat(r.summary()).isNull();
        assertThat(r.keywords()).isEmpty();
    }

    @Test
    void anUnreadableTextIsNotScreened() {
        storageDown = true;

        DocumentScreened r = screener(0, 0).on(processed());

        assertThat(r.screened()).isFalse();
        assertThat(r.note()).isEqualTo("The anonymized text could not be read");
        assertThat(windows).isEmpty();
    }
}
