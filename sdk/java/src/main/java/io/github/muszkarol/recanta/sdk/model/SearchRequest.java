package io.github.muszkarol.recanta.sdk.model;

import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @param spaces limits the search to these spaces; all granted spaces when empty
 * @param topK   number of chunks, 1 to 50; the server default when null
 */
public record SearchRequest(String query, List<String> spaces, @Nullable Integer topK) {

    public SearchRequest {
        spaces = spaces == null ? List.of() : List.copyOf(spaces);
    }

    public static SearchRequest of(String query) {
        return new SearchRequest(query, List.of(), null);
    }
}
