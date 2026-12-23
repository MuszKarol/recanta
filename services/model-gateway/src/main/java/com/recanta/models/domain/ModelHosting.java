package com.recanta.models.domain;

import com.recanta.commons.context.Classification;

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
