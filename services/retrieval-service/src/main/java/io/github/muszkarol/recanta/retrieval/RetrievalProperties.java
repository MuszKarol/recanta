package io.github.muszkarol.recanta.retrieval;

import io.github.muszkarol.recanta.retrieval.domain.ModelHosting;
import java.time.Duration;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param models          hosting of known model ids; any other model counts as external
 * @param failClosedLevel classification from which results wait for the usage event acknowledgement
 * @param traceTimeout    how long a fail-closed request waits for Kafka
 */
@ConfigurationProperties("recanta.retrieval")
public record RetrievalProperties(
        @Nullable VectorDb vectorDb,
        int candidates,
        int rrfK,
        @Nullable Integer failClosedLevel,
        @Nullable Duration traceTimeout,
        @Nullable Duration accessCacheTtl,
        @Nullable String catalogUrl,
        @Nullable String embeddingModel,
        int embeddingDimensions,
        @Nullable Map<String, ModelHosting> models) {

    public record VectorDb(String url, String username, String password, int poolSize) {

        public VectorDb {
            poolSize = poolSize <= 0 ? 10 : poolSize;
        }
    }

    public RetrievalProperties {
        candidates = candidates <= 0 ? 50 : candidates;
        rrfK = rrfK <= 0 ? 60 : rrfK;
        failClosedLevel = failClosedLevel == null ? 2 : failClosedLevel;
        traceTimeout = traceTimeout == null ? Duration.ofSeconds(2) : traceTimeout;
        accessCacheTtl = accessCacheTtl == null ? Duration.ofSeconds(30) : accessCacheTtl;
        catalogUrl = catalogUrl == null ? "http://localhost:3000/documents/{documentId}?version={versionId}" : catalogUrl;
        embeddingModel = embeddingModel == null ? "bge-m3" : embeddingModel;
        embeddingDimensions = embeddingDimensions <= 0 ? 1024 : embeddingDimensions;
        models = models == null ? Map.of() : Map.copyOf(models);
    }
}
