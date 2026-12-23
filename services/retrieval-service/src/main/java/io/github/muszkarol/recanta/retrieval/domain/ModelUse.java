package io.github.muszkarol.recanta.retrieval.domain;

import org.jspecify.annotations.Nullable;

/** The model that will read the retrieved knowledge; unknown models count as external. */
public record ModelUse(@Nullable String modelId, ModelHosting hosting) {}
