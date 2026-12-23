package io.github.muszkarol.recanta.retrieval.application.port.in;

import io.github.muszkarol.recanta.contracts.model.Channel;
import org.jspecify.annotations.Nullable;

/** Which adapter a request came through and which model will read the result. */
public record RequestOrigin(Channel channel, String toolName, @Nullable String modelId) {}
