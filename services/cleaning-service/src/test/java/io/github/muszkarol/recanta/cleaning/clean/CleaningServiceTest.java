package io.github.muszkarol.recanta.cleaning.clean;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.storage.InMemoryObjectStorage;
import io.github.muszkarol.recanta.contracts.events.DocumentCleaned;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CleaningServiceTest {

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");
    private static final String POLICY = """
            Klient może zwrócić towar zakupiony w sklepie internetowym w ciągu trzydziestu dni od daty doręczenia
            bez podawania przyczyny. Zwrot pieniędzy następuje w ciągu czternastu dni roboczych od otrzymania
            zwracanego towaru na rachunek bankowy wskazany przez klienta w formularzu zwrotu. Koszt odesłania
            towaru ponosi klient, chyba że towar jest wadliwy lub niezgodny z zamówieniem.""";

    private final InMemoryCleaningStore store = new InMemoryCleaningStore();
    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();
    private final List<EventEnvelope<?>> events = new ArrayList<>();
    private final CleaningService service = new CleaningService(store, storage, (topic, e) -> events.add(e),
            "recanta-clean", 3, Clock.fixed(T0, ZoneOffset.UTC));

    private DocumentExtracted extracted(String documentId, String versionId, String text, boolean ocr) {
        URI uri = storage.put("recanta-text", "acme/" + documentId + "/" + versionId + ".txt",
                text.getBytes(StandardCharsets.UTF_8), "text/plain");
        return new DocumentExtracted("acme", "spc_1", documentId, versionId, uri.toString(), "pl", text.length(), T0,
                ocr, null, 0, Map.of());
    }

    private DocumentCleaned last() {
        return (DocumentCleaned) events.getLast().payload();
    }

    @Test
    void writesCleanArtifactAndEmitsCleaned() {
        service.clean(extracted("doc_1", "ver_1", "\uFEFF" + POLICY.replace("dni", "dni\u200B"), true));

        DocumentCleaned cleaned = last();
        String text = new String(storage.get(URI.create(cleaned.cleanObjectUri())), StandardCharsets.UTF_8);
        assertThat(cleaned.cleanObjectUri()).isEqualTo("s3://recanta-clean/acme/doc_1/ver_1.txt");
        assertThat(text).isEqualTo(POLICY.strip());
        assertThat(cleaned.characters()).isEqualTo(text.length());
        assertThat(cleaned.language()).isEqualTo("pl");
        assertThat(cleaned.qualityScore()).isEqualTo(95);
        assertThat(cleaned.qualityIssues()).containsExactly("OCR");
        assertThat(cleaned.duplicateOf()).isNull();
    }

    @Test
    void reportsExactDuplicateInAnotherDocument() {
        service.clean(extracted("doc_1", "ver_1", POLICY, false));
        service.clean(extracted("doc_2", "ver_2", "  " + POLICY + "\n\n\n", false));

        assertThat(last().duplicateOf()).isEqualTo("ver_1");
        assertThat(last().exactDuplicate()).isTrue();
    }

    @Test
    void reportsNearDuplicate() {
        service.clean(extracted("doc_1", "ver_1", POLICY, false));
        service.clean(extracted("doc_2", "ver_2", POLICY.replace("czternastu", "siedmiu"), false));

        assertThat(last().duplicateOf()).isEqualTo("ver_1");
        assertThat(last().exactDuplicate()).isFalse();
    }

    @Test
    void newVersionOfTheSameDocumentIsNoDuplicate() {
        service.clean(extracted("doc_1", "ver_1", POLICY, false));
        service.clean(extracted("doc_1", "ver_2", POLICY, false));

        assertThat(last().duplicateOf()).isNull();
    }

    @Test
    void differentDocumentIsNoDuplicate() {
        service.clean(extracted("doc_1", "ver_1", POLICY, false));
        service.clean(extracted("doc_2", "ver_2", """
                Zasady pracy zdalnej obowiązują wszystkich pracowników zatrudnionych na podstawie umowy o pracę.
                Pracownik uzgadnia z przełożonym dni pracy zdalnej z tygodniowym wyprzedzeniem i potwierdza je
                w systemie kadrowym. Pracodawca zapewnia sprzęt oraz pokrywa koszty energii elektrycznej.""", false));

        assertThat(last().duplicateOf()).isNull();
    }

    @Test
    void isIdempotentForRedeliveredEvent() {
        DocumentExtracted event = extracted("doc_1", "ver_1", POLICY, false);

        service.clean(event);
        service.clean(event);

        assertThat(events).hasSize(1);
    }
}
