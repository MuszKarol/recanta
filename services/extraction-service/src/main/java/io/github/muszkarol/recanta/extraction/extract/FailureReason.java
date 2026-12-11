package io.github.muszkarol.recanta.extraction.extract;

public enum FailureReason {
    /** Password protected or DRM. */
    ENCRYPTED,
    /** Corrupt or unsupported content. */
    UNPARSEABLE,
    /** Parsed, but neither the text layer nor OCR produced any text. */
    NO_TEXT
}
