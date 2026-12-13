package io.github.muszkarol.recanta.reviews.domain;

/** A decision is pending until the owner reports whether it applied it. */
public enum DecisionState {
    PENDING,
    ACCEPTED,
    REFUSED
}
