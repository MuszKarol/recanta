package io.github.muszkarol.recanta.access.domain;

import org.jspecify.annotations.Nullable;

/** The model that will read the knowledge; anything not hosted locally counts as external. */
public record ModelUse(@Nullable String name, boolean local) {

    public static ModelUse of(@Nullable String name, @Nullable String hosting) {
        return new ModelUse(name, "local".equalsIgnoreCase(hosting));
    }

    public String hosting() {
        return local ? "local" : "external";
    }
}
