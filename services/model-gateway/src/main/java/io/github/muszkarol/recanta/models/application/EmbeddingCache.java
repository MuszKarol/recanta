package io.github.muszkarol.recanta.models.application;

import java.util.Collections;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Vectors already computed for a tenant. Implementations treat their own failures as misses, so an outage of the
 * cache never fails an embedding request.
 */
public interface EmbeddingCache {

    EmbeddingCache NONE = new EmbeddingCache() {
        @Override
        public List<float @Nullable []> get(String tenantId, String model, List<String> inputs) {
            return Collections.nCopies(inputs.size(), null);
        }

        @Override
        public void put(String tenantId, String model, List<String> inputs, List<float[]> vectors) {}
    };

    /** One entry per input, {@code null} where nothing is cached. */
    List<float @Nullable []> get(String tenantId, String model, List<String> inputs);

    void put(String tenantId, String model, List<String> inputs, List<float[]> vectors);
}
