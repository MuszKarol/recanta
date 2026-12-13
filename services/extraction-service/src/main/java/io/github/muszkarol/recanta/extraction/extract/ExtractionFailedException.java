package io.github.muszkarol.recanta.extraction.extract;

import org.jspecify.annotations.Nullable;

/** The file cannot be turned into text; retrying will not help. */
public class ExtractionFailedException extends RuntimeException {

    private final FailureReason reason;

    public ExtractionFailedException(FailureReason reason, String message, @Nullable Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public FailureReason reason() {
        return reason;
    }
}
