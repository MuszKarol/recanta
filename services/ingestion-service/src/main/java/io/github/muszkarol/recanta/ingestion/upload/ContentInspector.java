package io.github.muszkarol.recanta.ingestion.upload;

import java.io.IOException;
import java.io.UncheckedIOException;
import org.apache.tika.Tika;
import org.apache.tika.io.TikaInputStream;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.apache.tika.parser.ParseContext;
import org.springframework.stereotype.Component;

/** Detects the media type from the bytes; the client-supplied Content-Type is only a hint. */
@Component
public class ContentInspector {

    private final Tika tika = new Tika();

    public String detect(byte[] content, String filename) {
        Metadata metadata = new Metadata();
        metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, filename);
        try (TikaInputStream in = TikaInputStream.get(content)) {
            return tika.getDetector().detect(in, metadata, new ParseContext()).getBaseType().toString();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
