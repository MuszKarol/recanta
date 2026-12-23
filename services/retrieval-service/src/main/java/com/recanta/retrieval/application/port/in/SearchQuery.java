package com.recanta.retrieval.application.port.in;

import com.recanta.contracts.model.Channel;
import java.util.List;
import org.jspecify.annotations.Nullable;

public record SearchQuery(String query, List<String> spaces, int topK, @Nullable String modelId, Channel channel,
        String toolName) {

    public SearchQuery {
        spaces = List.copyOf(spaces);
    }
}
