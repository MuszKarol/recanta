package io.github.muszkarol.recanta.models.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.models.domain.ModelCatalog;
import io.github.muszkarol.recanta.models.domain.ModelProtocol;
import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class EmbeddingCacheTest {

    static class MapCache implements EmbeddingCache {
        final Map<String, float[]> entries = new HashMap<>();

        @Override
        public List<float @Nullable []> get(String tenantId, String model, List<String> inputs) {
            return inputs.stream().map(i -> entries.get(tenantId + "/" + model + "/" + i)).toList();
        }

        @Override
        public void put(String tenantId, String model, List<String> inputs, List<float[]> vectors) {
            for (int i = 0; i < inputs.size(); i++) {
                entries.put(tenantId + "/" + model + "/" + inputs.get(i), vectors.get(i));
            }
        }
    }

    final RecordingClient client = new RecordingClient();
    final MapCache cache = new MapCache();
    final ModelService service = new ModelService(
            new ModelCatalog(RestrictedDataStaysLocalTest.MODELS, RestrictedDataStaysLocalTest.LOCAL_HOSTS),
            new GuardedModelInvoker(Map.of(ModelProtocol.OLLAMA, client, ModelProtocol.OPENAI, client,
                    ModelProtocol.TEI, client)), e -> {}, Clock.systemUTC(), 8, cache, Classification.INTERNAL);

    static CallerContext caller(String tenant) {
        return new CallerContext(tenant, "svc", null, "indexing-service", null, null, null,
                Set.of(ModelService.INVOKE_SCOPE));
    }

    ModelService.Embeddings embed(String tenant, Classification classification, String... inputs) {
        return service.embed(caller(tenant), new ModelService.EmbeddingRequest("bge-m3", classification,
                List.of(inputs)));
    }

    @Test
    void computesOnlyTheInputsNotSeenBeforeAndKeepsTheirOrder() {
        cache.put("acme", "bge-m3", List.of("b"), List.of(new float[] {0, 1}));

        var result = embed("acme", Classification.INTERNAL, "a", "b", "c");

        assertThat(client.calls).containsExactly("bge-m3");
        assertThat(result.vectors()).containsExactly(new float[] {1, 0}, new float[] {0, 1}, new float[] {1, 0});
        assertThat(cache.entries).containsKeys("acme/bge-m3/a", "acme/bge-m3/c");

        embed("acme", Classification.PUBLIC, "c", "a");
        assertThat(client.calls).hasSize(1);
    }

    @Test
    void tenantsDoNotShareVectors() {
        embed("acme", Classification.INTERNAL, "a");
        embed("globex", Classification.INTERNAL, "a");

        assertThat(client.calls).hasSize(2);
    }

    @Test
    void vectorsOfDataAboveTheLimitAreNeitherReadNorKept() {
        cache.put("acme", "bge-m3", List.of("a"), List.of(new float[] {0, 1}));

        var result = embed("acme", Classification.CONFIDENTIAL, "a", "b");

        assertThat(result.vectors()).containsExactly(new float[] {1, 0}, new float[] {1, 0});
        assertThat(cache.entries).containsOnlyKeys("acme/bge-m3/a");
    }

    @Test
    void entriesOfAnotherSizeAreReplaced() {
        cache.put("acme", "bge-m3", List.of("a"), List.of(new float[] {0, 1, 0}));

        var result = embed("acme", Classification.INTERNAL, "a", "b");

        assertThat(result.dimensions()).isEqualTo(2);
        assertThat(cache.entries.get("acme/bge-m3/a")).containsExactly(1, 0);
    }
}
