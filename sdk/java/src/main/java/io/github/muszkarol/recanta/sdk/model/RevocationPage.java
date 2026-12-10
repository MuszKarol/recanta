package io.github.muszkarol.recanta.sdk.model;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** @param nextCursor pass to the next call; unchanged when the page is empty */
public record RevocationPage(List<Revocation> items, @Nullable String nextCursor) {

    public RevocationPage {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
