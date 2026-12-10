package io.github.muszkarol.recanta.retrieval.application;

import io.github.muszkarol.recanta.retrieval.domain.ModelHosting;
import io.github.muszkarol.recanta.retrieval.domain.ModelUse;
import java.time.Duration;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * @param candidates   chunks fetched from each of the dense and full-text searches before fusion
 * @param rrfK         reciprocal rank fusion constant
 * @param failClosedLevel lowest classification for which the usage event must be acknowledged before answering
 * @param catalogUrl   citation link template with {documentId} and {versionId}
 */
public record RetrievalSettings(
        int candidates,
        int rrfK,
        int failClosedLevel,
        Duration accessCacheTtl,
        String catalogUrl,
        Map<String, ModelHosting> models) {

    public RetrievalSettings {
        models = Map.copyOf(models);
    }

    public static RetrievalSettings defaults() {
        return new RetrievalSettings(50, 60, 2, Duration.ofSeconds(30),
                "https://recanta.local/catalog/documents/{documentId}?version={versionId}", Map.of());
    }

    public ModelUse model(@Nullable String modelId) {
        ModelHosting hosting = modelId == null ? ModelHosting.EXTERNAL
                : models.getOrDefault(modelId, ModelHosting.EXTERNAL);
        return new ModelUse(modelId, hosting);
    }

    public String citationUrl(String documentId, String versionId) {
        return catalogUrl.replace("{documentId}", documentId).replace("{versionId}", versionId);
    }
}
