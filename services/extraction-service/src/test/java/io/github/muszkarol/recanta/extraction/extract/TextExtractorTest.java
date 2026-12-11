package io.github.muszkarol.recanta.extraction.extract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.muszkarol.recanta.extraction.ExtractionProperties;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class TextExtractorTest {

    private static final ExtractionProperties.Ocr OCR = new ExtractionProperties.Ocr(true, "pol+eng", null, null, 0);
    private static final List<String> SCAN = List.of("Polityka zwrotow towaru", "Termin zwrotu wynosi 30 dni");

    private final TextExtractor extractor = new TextExtractor(100_000, OCR);

    @Test
    void keepsTableCellsApartAndCountsTables() {
        String html = """
                <html><head><title>Cennik usług</title></head><body>
                <p>Cennik obowiązuje od pierwszego stycznia dla wszystkich klientów.</p>
                <table><tr><th>Usługa</th><th>Cena</th></tr><tr><td>Montaż</td><td>120 zł</td></tr></table>
                </body></html>
                """;

        var result = extractor.extract(html.getBytes(StandardCharsets.UTF_8));

        assertThat(result.text()).contains("Usługa\tCena\nMontaż\t120 zł");
        assertThat(result.tables()).isEqualTo(1);
        assertThat(result.metadata()).containsEntry("title", "Cennik usług");
        assertThat(result.ocr()).isFalse();
        assertThat(result.language()).isEqualTo("pl");
    }

    @Test
    void readsPageCountAndPropertiesOfPdf() {
        byte[] pdf = Documents.textPdf("Regulamin", List.of("Strona pierwsza regulaminu", "Strona druga"));

        var result = extractor.extract(pdf);

        assertThat(result.pages()).isEqualTo(2);
        assertThat(result.text()).contains("Strona pierwsza regulaminu").contains("Strona druga");
        assertThat(result.metadata()).containsEntry("title", "Regulamin");
        assertThat(result.ocr()).isFalse();
    }

    @Test
    void recognizesTextOfScannedPdf() {
        assumeTrue(extractor.ocrAvailable(), "Tesseract is not installed");

        var result = extractor.extract(Documents.scannedPdf(Documents.scan(SCAN)));

        assertThat(result.ocr()).isTrue();
        assertThat(result.pages()).isEqualTo(1);
        assertThat(result.text()).containsIgnoringCase("zwrotow").contains("30 dni");
    }

    @Test
    void recognizesTextOfImage() {
        assumeTrue(extractor.ocrAvailable(), "Tesseract is not installed");

        var result = extractor.extract(Documents.png(Documents.scan(SCAN)));

        assertThat(result.ocr()).isTrue();
        assertThat(result.text()).contains("30 dni");
    }

    @Test
    void scanWithoutOcrHasNoText() {
        var noOcr = new TextExtractor(100_000, new ExtractionProperties.Ocr(false, null, null, null, 0));

        assertThatThrownBy(() -> noOcr.extract(Documents.scannedPdf(Documents.scan(SCAN))))
                .isInstanceOfSatisfying(ExtractionFailedException.class,
                        e -> assertThat(e.reason()).isEqualTo(FailureReason.NO_TEXT));
    }

    @Test
    void rejectsCorruptFile() {
        byte[] corrupt = "%PDF-1.7\n1 0 obj << /Type /Catalog".getBytes(StandardCharsets.US_ASCII);

        assertThatThrownBy(() -> extractor.extract(corrupt))
                .isInstanceOfSatisfying(ExtractionFailedException.class,
                        e -> assertThat(e.reason()).isEqualTo(FailureReason.UNPARSEABLE));
    }

    @Test
    void truncatesAtLimit() {
        var small = new TextExtractor(40, OCR);

        var result = small.extract(("<p>" + "słowo ".repeat(50) + "</p>").getBytes(StandardCharsets.UTF_8));

        assertThat(result.truncated()).isTrue();
        assertThat(result.text().length()).isLessThanOrEqualTo(40);
    }

    @Test
    void normalizesWhitespaceButKeepsCells() {
        assertThat(TextExtractor.normalize("  a \u00A0 b \r\n\r\n\r\n\n c \t d\t\t\n")).isEqualTo("a b\n\nc\td");
    }
}
