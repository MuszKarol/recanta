package io.github.muszkarol.recanta.models.domain;

import io.github.muszkarol.recanta.commons.context.Classification;

/** Where a model runs decides the highest classification it may ever see, whatever the configuration says. */
public enum ModelHosting {
    LOCAL(Classification.RESTRICTED),
    EXTERNAL(Classification.INTERNAL);

    private final Classification cap;

    ModelHosting(Classification cap) {
        this.cap = cap;
    }

    public Classification cap() {
        return cap;
    }
}
