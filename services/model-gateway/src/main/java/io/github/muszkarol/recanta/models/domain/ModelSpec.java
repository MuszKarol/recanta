package io.github.muszkarol.recanta.models.domain;

import io.github.muszkarol.recanta.commons.context.Classification;
import java.net.URI;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A model the gateway can call.
 *
 * @param providerModel the model name on the model server
 * @param declaredMax   the highest classification configured for the model; the hosting cap still applies
 * @param apiKey        bearer token for the model server, if it needs one
 */
public record ModelSpec(
        String id,
        ModelKind kind,
        ModelHosting hosting,
        ModelProtocol protocol,
        URI baseUrl,
        String providerModel,
        Classification declaredMax,
        @Nullable Integer dimensions,
        @Nullable String apiKey) {

    public ModelSpec {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(hosting, "hosting");
        Objects.requireNonNull(protocol, "protocol");
        Objects.requireNonNull(baseUrl, "baseUrl");
        Objects.requireNonNull(declaredMax, "declaredMax");
        providerModel = providerModel == null || providerModel.isBlank() ? id : providerModel;
    }

    public Classification maxClassification() {
        return declaredMax.level() <= hosting.cap().level() ? declaredMax : hosting.cap();
    }

    public boolean accepts(Classification classification) {
        return classification.atMost(maxClassification().level());
    }

    @Override
    public String toString() {
        return "ModelSpec[" + id + ", " + kind + ", " + hosting + ", " + baseUrl.getHost() + "]";
    }
}
