package io.github.muszkarol.recanta.cleaning.clean;

public enum QualityIssue {
    /** Too little text to be useful as knowledge. */
    TOO_SHORT,
    /** Mostly digits and symbols. */
    LOW_LETTER_RATIO,
    /** Replacement characters or UTF-8 read as a single-byte code page. */
    ENCODING_ERRORS,
    /** Many tokens mix letters with stray symbols, typical of poor OCR. */
    NOISY_TEXT,
    /** The same lines over and over. */
    REPETITIVE,
    /** Text came from OCR and may contain misread words. */
    OCR
}
