package io.github.muszkarol.recanta.models;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.models.domain.ModelHosting;
import io.github.muszkarol.recanta.models.domain.ModelKind;
import io.github.muszkarol.recanta.models.domain.ModelProtocol;
import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param catalog        models in preference order
 * @param localHosts     hosts a LOCAL model may use; a leading dot matches subdomains
 * @param embeddingCache vectors kept in Redis, up to a classification
 */
@ConfigurationProperties("recanta.models")
public record ModelGatewayProperties(
        @Nullable List<Model> catalog,
        @Nullable List<String> localHosts,
        @Nullable Duration timeout,
        @Nullable Integer maxBatch,
        @Nullable CacheSettings embeddingCache) {

    public record CacheSettings(boolean enabled, @Nullable Duration ttl,
            @Nullable Classification maxClassification) {

        public CacheSettings {
            ttl = ttl == null ? Duration.ofDays(7) : ttl;
            maxClassification = maxClassification == null ? Classification.INTERNAL : maxClassification;
        }
    }

    public record Model(String id, ModelKind kind, ModelHosting hosting, ModelProtocol protocol, URI baseUrl,
            @Nullable String providerModel, @Nullable Classification maxClassification, @Nullable Integer dimensions,
            @Nullable String apiKey) {

        ModelSpec toSpec() {
            return new ModelSpec(id, kind, hosting, protocol, baseUrl, providerModel,
                    maxClassification == null ? hosting.cap() : maxClassification, dimensions, apiKey);
        }
    }

    public ModelGatewayProperties {
        catalog = catalog == null ? List.of() : catalog;
        localHosts = localHosts == null ? List.of("localhost", "127.0.0.1", ".svc", ".svc.cluster.local")
                : localHosts;
        timeout = timeout == null ? Duration.ofSeconds(60) : timeout;
        maxBatch = maxBatch == null ? 128 : maxBatch;
        embeddingCache = embeddingCache == null ? new CacheSettings(false, null, null) : embeddingCache;
    }

    public List<ModelSpec> specs() {
        return catalog.stream().map(Model::toSpec).toList();
    }
}
