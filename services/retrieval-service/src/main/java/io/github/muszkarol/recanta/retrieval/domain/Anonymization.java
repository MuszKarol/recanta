package io.github.muszkarol.recanta.retrieval.domain;

/** Form in which a grant lets an agent see personal data that privacy-service replaced. */
public enum Anonymization {
    /** Stable pseudonym markers such as {@code [PESEL:tok_...]}, so an agent can tell subjects apart. */
    PSEUDONYMIZED,
    /** Type only, such as {@code [PESEL]}: subjects cannot be correlated across chunks. */
    MASKED;

    public Anonymization stricter(Anonymization other) {
        return compareTo(other) >= 0 ? this : other;
    }
}
