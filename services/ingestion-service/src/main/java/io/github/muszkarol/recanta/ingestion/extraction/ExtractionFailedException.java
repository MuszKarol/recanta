package io.github.muszkarol.recanta.ingestion.extraction;

public class ExtractionFailedException extends RuntimeException {

    public ExtractionFailedException(String message, Throwable cause) {
        super(message, cause);
    }
}
