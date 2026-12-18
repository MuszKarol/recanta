package io.github.muszkarol.recanta.extraction.extract;

import io.github.muszkarol.recanta.extraction.ExtractionProperties;
import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.tika.exception.EncryptedDocumentException;
import org.apache.tika.exception.TikaConfigException;
import org.apache.tika.exception.TikaException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.language.detect.LanguageDetector;
import org.apache.tika.language.detect.LanguageResult;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.Office;
import org.apache.tika.metadata.PDF;
import org.apache.tika.metadata.PagedText;
import org.apache.tika.metadata.Property;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.parser.Parser;
import org.apache.tika.parser.ocr.TesseractOCRConfig;
import org.apache.tika.parser.ocr.TesseractOCRParser;
import org.apache.tika.parser.pages.PagesConfig;
import org.apache.tika.parser.pages.TextPolicy;
import org.apache.tika.parser.pdf.PDFParserConfig;
import org.apache.tika.sax.BodyContentHandler;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.xml.sax.SAXException;

/**
 * Tika parsing with Tesseract OCR for images and PDF pages without a text layer. Text, page count, table count
 * and document properties come from one pass.
 */
public class TextExtractor {

    public record Extracted(
            String text,
            @Nullable String language,
            boolean truncated,
            boolean ocr,
            @Nullable Integer pages,
            int tables,
            Map<String, String> metadata) {}

    private static final Logger LOG = LoggerFactory.getLogger(TextExtractor.class);
    private static final int MAX_METADATA_VALUE = 500;
    private static final Map<String, Property[]> METADATA = metadataKeys();

    private final AutoDetectParser parser = new AutoDetectParser();
    private final LanguageDetector languages;
    private final int maxCharacters;
    private final ExtractionProperties.Ocr ocr;
    private final boolean ocrAvailable;

    public TextExtractor(int maxCharacters, ExtractionProperties.Ocr ocr) {
        this.maxCharacters = maxCharacters;
        this.ocr = ocr;
        this.ocrAvailable = ocr.enabled() && tesseractInstalled(ocr);
        try {
            this.languages = LanguageDetector.getDefaultLanguageDetector().loadModels();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load language models", e);
        }
    }

    public boolean ocrAvailable() {
        return ocrAvailable;
    }

    public Extracted extract(byte[] content) {
        var collector = new TextCollector(maxCharacters);
        var metadata = new Metadata();
        try (TikaInputStream in = TikaInputStream.get(content)) {
            parser.parse(in, new BodyContentHandler(collector), metadata, context());
        } catch (EncryptedDocumentException e) {
            throw new ExtractionFailedException(FailureReason.ENCRYPTED, "Document is encrypted", e);
        } catch (IOException | SAXException | TikaException e) {
            // Parsers may wrap the collector's stop signal; reaching the limit keeps the text collected so far.
            if (!collector.truncated()) {
                throw new ExtractionFailedException(FailureReason.UNPARSEABLE, "Cannot parse document", e);
            }
        }
        String text = normalize(collector.text());
        if (text.isEmpty()) {
            throw new ExtractionFailedException(FailureReason.NO_TEXT,
                    ocrAvailable ? "No text found" : "No text layer and OCR is not available", null);
        }
        return new Extracted(text, detectLanguage(text), collector.truncated(), usedOcr(metadata), pages(metadata),
                collector.tables(), properties(metadata));
    }

    private ParseContext context() {
        var context = new ParseContext();
        context.set(Parser.class, parser);
        var tesseract = new TesseractOCRConfig();
        tesseract.setSkipOcr(!ocrAvailable);
        tesseract.setLanguage(ocr.languages());
        tesseract.setTimeoutMillis(ocr.timeout().toMillis());
        context.set(TesseractOCRConfig.class, tesseract);
        var pageOcr = new PagesConfig.Ocr();
        pageOcr.setMaxPages(ocr.maxPages());
        var pages = new PagesConfig();
        pages.setText(ocrAvailable ? TextPolicy.AUTO : TextPolicy.EXTRACT);
        pages.setOcr(pageOcr);
        var pdf = new PDFParserConfig();
        pdf.setPages(pages);
        pdf.setExtractInlineImages(ocrAvailable);
        context.set(PDFParserConfig.class, pdf);
        return context;
    }

    private static boolean usedOcr(Metadata metadata) {
        Integer ocrPages = metadata.getInt(PDF.OCR_PAGE_COUNT);
        return (ocrPages != null && ocrPages > 0) || Arrays.stream(metadata.getValues(TikaCoreProperties.TIKA_PARSED_BY))
                .anyMatch(p -> p.endsWith(TesseractOCRParser.class.getSimpleName()));
    }

    private static @Nullable Integer pages(Metadata metadata) {
        Integer pages = metadata.getInt(PagedText.N_PAGES);
        return pages != null ? pages : metadata.getInt(Office.PAGE_COUNT);
    }

    private static Map<String, String> properties(Metadata metadata) {
        Map<String, String> out = new LinkedHashMap<>();
        METADATA.forEach((name, keys) -> {
            for (Property key : keys) {
                String value = metadata.get(key);
                if (value != null && !value.isBlank()) {
                    value = value.strip();
                    out.put(name, value.length() > MAX_METADATA_VALUE ? value.substring(0, MAX_METADATA_VALUE) : value);
                    return;
                }
            }
        });
        return out;
    }

    private static Map<String, Property[]> metadataKeys() {
        Map<String, Property[]> keys = new LinkedHashMap<>();
        keys.put("title", new Property[] {TikaCoreProperties.TITLE});
        keys.put("author", new Property[] {TikaCoreProperties.CREATOR});
        keys.put("subject", new Property[] {TikaCoreProperties.SUBJECT});
        keys.put("created", new Property[] {TikaCoreProperties.CREATED});
        keys.put("modified", new Property[] {TikaCoreProperties.MODIFIED});
        keys.put("producer", new Property[] {PDF.PRODUCER});
        return keys;
    }

    private @Nullable String detectLanguage(String text) {
        if (text.length() < 20) {
            return null;
        }
        LanguageResult result = languages.detect(text.length() > 20_000 ? text.substring(0, 20_000) : text);
        return result.isReasonablyCertain() ? result.getLanguage() : null;
    }

    private static boolean tesseractInstalled(ExtractionProperties.Ocr ocr) {
        try {
            var config = new TesseractOCRConfig();
            if (ocr.tesseractPath() != null) {
                config.setTesseractPath(ocr.tesseractPath());
            }
            boolean installed = new TesseractOCRParser(config).hasTesseract();
            if (!installed) {
                LOG.warn("Tesseract not found; scanned documents will fail with NO_TEXT");
            }
            return installed;
        } catch (TikaConfigException e) {
            LOG.warn("Tesseract configuration rejected: {}", e.getMessage());
            return false;
        }
    }

    static String normalize(String text) {
        return text.replace("\r\n", "\n")
                .replace('\u00A0', ' ')
                .replaceAll("[ \\x0B\\f]+", " ")
                .replaceAll(" *\t *", "\t")
                .replaceAll("(?<!\t)\t++\n", "\n")
                .replaceAll(" *\n *", "\n")
                .replaceAll("\n{3,}", "\n\n")
                .strip();
    }
}
