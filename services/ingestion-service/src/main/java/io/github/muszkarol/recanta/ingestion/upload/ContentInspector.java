package io.github.muszkarol.recanta.ingestion.upload;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Map;
import java.util.Set;
import org.apache.tika.Tika;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.ParseContext;
import org.springframework.stereotype.Component;

/** Detects the media type from the bytes; the client-supplied Content-Type is only a hint. */
@Component
public class ContentInspector {

    private static final String ZIP = "application/zip";

    /** Entries a zip must hold before the filename may narrow it to an office format. */
    private static final Map<String, Set<String>> CONTAINER_ENTRIES = Map.of(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            Set.of("[Content_Types].xml", "word/document.xml"),
            "application/vnd.oasis.opendocument.text", Set.of("mimetype", "content.xml"));

    private final Tika tika = new Tika();

    public String detect(byte[] content, String filename) {
        Metadata metadata = new Metadata();
        metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, filename);
        try (TikaInputStream in = TikaInputStream.get(content)) {
            String type = tika.getDetector().detect(in, metadata, new ParseContext()).getBaseType().toString();
            Set<String> required = CONTAINER_ENTRIES.get(type);
            if (required != null && !ZipDirectory.entryNames(content).containsAll(required)) {
                return ZIP;
            }
            return type;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
