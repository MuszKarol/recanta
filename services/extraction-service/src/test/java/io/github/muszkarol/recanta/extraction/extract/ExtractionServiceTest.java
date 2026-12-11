package io.github.muszkarol.recanta.extraction.extract;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.storage.InMemoryObjectStorage;
import io.github.muszkarol.recanta.contracts.events.AnswerReingested;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentExtractionFailed;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.extraction.ExtractionProperties;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ExtractionServiceTest {

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");

    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();
    private final Map<String, Extraction> stored = new HashMap<>();
    private final List<String> topics = new ArrayList<>();
    private final List<EventEnvelope<?>> events = new ArrayList<>();

    private final ExtractionStore store = new ExtractionStore() {
        @Override
        public Optional<Extraction> find(String tenantId, String versionId) {
            return Optional.ofNullable(stored.get(tenantId + "/" + versionId));
        }

        @Override
        public void save(Extraction e) {
            stored.putIfAbsent(e.tenantId() + "/" + e.versionId(), e);
        }
    };

    private final ExtractionService service = new ExtractionService(store, storage,
            new TextExtractor(10_000, new ExtractionProperties.Ocr(false, null, null, null, 0)),
            new ReceiptScanner(JsonMapper.builder().build()), (topic, e) -> {
                topics.add(topic);
                events.add(e);
            }, "recanta-text", Clock.fixed(T0, ZoneOffset.UTC));

    private DocumentUploaded upload(byte[] content, String type) {
        URI raw = storage.put("recanta-raw", "acme/doc_1/ver_1/file", content, type);
        return new DocumentUploaded("acme", "spc_1", "doc_1", "ver_1", 1, raw.toString(), type, "a".repeat(64),
                "editor-1", T0, "Zwroty", List.of());
    }

    private DocumentUploaded html(String body) {
        return upload(("<html><body>" + body + "</body></html>").getBytes(StandardCharsets.UTF_8), "text/html");
    }

    @Test
    void writesTextArtifactAndEmitsExtracted() {
        service.extract(html("""
                <h1>Polityka zwrotów</h1>
                <p>Klient może zwrócić towar w ciągu trzydziestu dni od daty zakupu bez podawania przyczyny.</p>
                <table><tr><td>Termin</td><td>30 dni</td></tr></table>
                """));

        var payload = (DocumentExtracted) events.getFirst().payload();
        String text = new String(storage.get(URI.create(payload.textObjectUri())), StandardCharsets.UTF_8);
        assertThat(text).startsWith("Polityka zwrotów").contains("Termin\t30 dni");
        assertThat(payload.textObjectUri()).isEqualTo("s3://recanta-text/acme/doc_1/ver_1.txt");
        assertThat(payload.language()).isEqualTo("pl");
        assertThat(payload.characters()).isEqualTo(text.length());
        assertThat(payload.tables()).isEqualTo(1);
        assertThat(payload.ocr()).isFalse();
        assertThat(stored.get("acme/ver_1").status()).isEqualTo(Extraction.Status.EXTRACTED);
    }

    @Test
    void isIdempotentForRedeliveredEvent() {
        DocumentUploaded event = html("<p>Tekst dokumentu do ekstrakcji, wystarczająco długi.</p>");

        service.extract(event);
        service.extract(event);

        assertThat(events).hasSize(1);
    }

    @Test
    void reportsUnreadableFileOnce() {
        DocumentUploaded event = upload("%PDF-1.7\n1 0 obj <<".getBytes(StandardCharsets.US_ASCII),
                "application/pdf");

        service.extract(event);
        service.extract(event);

        assertThat(topics).containsExactly("recanta.curation.document_extraction_failed.v1");
        assertThat(events.getFirst().payload()).isEqualTo(
                new DocumentExtractionFailed("acme", "spc_1", "doc_1", "ver_1", "UNPARSEABLE", T0));
        assertThat(stored.get("acme/ver_1").failure()).isEqualTo(FailureReason.UNPARSEABLE);
    }

    private static String receipt(String typ, String tenant, String answerId) {
        Base64.Encoder b64 = Base64.getUrlEncoder().withoutPadding();
        String header = b64.encodeToString(("{\"alg\":\"EdDSA\",\"typ\":\"" + typ + "\",\"kid\":\"k1\"}")
                .getBytes(StandardCharsets.UTF_8));
        String claims = b64.encodeToString(("{\"iss\":\"recanta\",\"sub\":\"" + answerId + "\",\"tid\":\""
                + tenant + "\",\"agt\":\"support-bot\"}").getBytes(StandardCharsets.UTF_8));
        return header + "." + claims + "." + "s".repeat(86);
    }

    @Test
    void reportsAnswerReceiptsFoundInTheText() {
        service.extract(html("<p>Odpowiedź z czatu, wklejona do procedury.</p><p>Potwierdzenie: "
                + receipt("recanta-receipt+jws", "acme", "ans_1") + "</p><p>Obca firma: "
                + receipt("recanta-receipt+jws", "globex", "ans_2") + " oraz zwykły token "
                + receipt("JWT", "acme", "ans_3") + "</p>"));

        assertThat(events).hasSize(2);
        assertThat(events.get(1).payload()).isEqualTo(
                new AnswerReingested("acme", "ans_1", "spc_1", "doc_1", "ver_1", T0));
    }
}
