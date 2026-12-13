package io.github.muszkarol.recanta.ingestion.extraction;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.storage.InMemoryObjectStorage;
import io.github.muszkarol.recanta.contracts.events.AnswerReingested;
import io.github.muszkarol.recanta.contracts.events.DocumentExtracted;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.ingestion.IngestionProperties;
import io.github.muszkarol.recanta.ingestion.upload.InMemoryUploadStore;
import io.github.muszkarol.recanta.ingestion.upload.Upload;
import io.github.muszkarol.recanta.ingestion.upload.UploadStatus;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ExtractionServiceTest {

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");

    private final InMemoryUploadStore store = new InMemoryUploadStore();
    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();
    private final List<EventEnvelope<?>> events = new ArrayList<>();
    private final ExtractionService service = new ExtractionService(store, storage, new TextExtractor(10_000),
            new ReceiptScanner(JsonMapper.builder().build()), (topic, e) -> events.add(e), new IngestionProperties(null, null, null, 0),
            Clock.fixed(T0, ZoneOffset.UTC));

    private DocumentUploaded upload(String html) {
        URI raw = storage.put("recanta-raw", "acme/doc_1/ver_1/a.html", html.getBytes(StandardCharsets.UTF_8),
                "text/html");
        store.save(new Upload("ver_1", "acme", "spc_1", "doc_1", 1, "Zwroty", "a.html", "text/html", html.length(),
                "a".repeat(64), raw, null, null, UploadStatus.STORED, null, "editor-1", T0));
        return new DocumentUploaded("acme", "spc_1", "doc_1", "ver_1", 1, raw.toString(), "text/html",
                "a".repeat(64), "editor-1", T0, "Zwroty", List.of());
    }

    @Test
    void extractsTextDetectsLanguageAndEmitsEvent() {
        DocumentUploaded event = upload("""
                <html><body><h1>Polityka zwrotów</h1>
                <p>Klient może zwrócić towar w ciągu trzydziestu dni od daty zakupu bez podawania przyczyny.
                Zwrot pieniędzy następuje w ciągu czternastu dni roboczych.</p></body></html>
                """);

        service.extract(event);

        Upload extracted = store.uploads.get("ver_1");
        assertThat(extracted.status()).isEqualTo(UploadStatus.EXTRACTED);
        String text = new String(storage.get(extracted.textUri()), StandardCharsets.UTF_8);
        assertThat(text).startsWith("Polityka zwrotów").doesNotContain("<p>");
        var payload = (DocumentExtracted) events.getFirst().payload();
        assertThat(payload.language()).isEqualTo("pl");
        assertThat(payload.characters()).isEqualTo(text.length());
    }

    @Test
    void isIdempotentForRedeliveredEvent() {
        DocumentUploaded event = upload("<p>Tekst dokumentu do ekstrakcji, wystarczająco długi.</p>");

        service.extract(event);
        service.extract(event);

        assertThat(events).hasSize(1);
    }

    @Test
    void normalizesWhitespace() {
        assertThat(TextExtractor.normalize("  a \t b \r\n\r\n\r\n\n c  ")).isEqualTo("a b\n\nc");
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
        DocumentUploaded event = upload("<p>Odpowiedź z czatu, wklejona do procedury.</p><p>Potwierdzenie: "
                + receipt("recanta-receipt+jws", "acme", "ans_1") + "</p><p>Obca firma: "
                + receipt("recanta-receipt+jws", "globex", "ans_2") + " oraz zwykły token "
                + receipt("JWT", "acme", "ans_3") + "</p>");

        service.extract(event);

        assertThat(events).hasSize(2);
        assertThat(events.get(1).payload()).isEqualTo(
                new AnswerReingested("acme", "ans_1", "spc_1", "doc_1", "ver_1", T0));
    }
}
