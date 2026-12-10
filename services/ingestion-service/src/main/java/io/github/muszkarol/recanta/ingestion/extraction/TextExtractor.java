package io.github.muszkarol.recanta.ingestion.extraction;

import java.io.IOException;
import org.apache.tika.exception.TikaException;
import org.apache.tika.exception.WriteLimitReachedException;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.language.detect.LanguageDetector;
import org.apache.tika.language.detect.LanguageResult;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.parser.AutoDetectParser;
import org.apache.tika.parser.ParseContext;
import org.apache.tika.sax.BodyContentHandler;
import org.jspecify.annotations.Nullable;
import org.xml.sax.SAXException;

/** Tika-based extraction (the MVP module of the future extraction-service). */
public class TextExtractor {

    public record Extracted(String text, @Nullable String language, boolean truncated) {}

    private final AutoDetectParser parser = new AutoDetectParser();
    private final LanguageDetector languages;
    private final int maxCharacters;

    public TextExtractor(int maxCharacters) {
        this.maxCharacters = maxCharacters;
        try {
            this.languages = LanguageDetector.getDefaultLanguageDetector().loadModels();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load language models", e);
        }
    }

    public Extracted extract(byte[] content) {
        var handler = new BodyContentHandler(maxCharacters);
        boolean truncated = false;
        try (TikaInputStream in = TikaInputStream.get(content)) {
            parser.parse(in, handler, new Metadata(), new ParseContext());
        } catch (SAXException e) {
            if (!WriteLimitReachedException.isWriteLimitReached(e)) {
                throw new ExtractionFailedException("Cannot parse document", e);
            }
            truncated = true;
        } catch (IOException | TikaException e) {
            throw new ExtractionFailedException("Cannot parse document", e);
        }
        String text = normalize(handler.toString());
        return new Extracted(text, detectLanguage(text), truncated);
    }

    private @Nullable String detectLanguage(String text) {
        if (text.length() < 20) {
            return null;
        }
        LanguageResult result = languages.detect(text.length() > 20_000 ? text.substring(0, 20_000) : text);
        return result.isReasonablyCertain() ? result.getLanguage() : null;
    }

    static String normalize(String text) {
        return text.replace("\r\n", "\n")
                .replaceAll("[ \\t\\x0B\\f]+", " ")
                .replaceAll(" *\n *", "\n")
                .replaceAll("\n{3,}", "\n\n")
                .strip();
    }
}
