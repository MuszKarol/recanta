package io.github.muszkarol.recanta.models.domain;

import io.github.muszkarol.recanta.commons.context.Classification;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Configured models in preference order. A model marked LOCAL must point at a host on the local list, so an
 * external API cannot be relabelled as local to receive Restricted data.
 */
public final class ModelCatalog {

    private final List<ModelSpec> models;

    public ModelCatalog(List<ModelSpec> models, List<String> localHosts) {
        Set<String> ids = new HashSet<>();
        for (ModelSpec m : models) {
            if (!ids.add(m.id())) {
                throw new IllegalStateException("Duplicate model id " + m.id());
            }
            if (!m.protocol().supports(m.kind())) {
                throw new IllegalStateException("Model " + m.id() + ": " + m.protocol() + " has no " + m.kind()
                        + " API");
            }
            if (m.hosting() == ModelHosting.LOCAL && !isLocal(m.baseUrl().getHost(), localHosts)) {
                throw new IllegalStateException("Model " + m.id() + " is marked LOCAL but " + m.baseUrl().getHost()
                        + " is not a local host");
            }
        }
        this.models = List.copyOf(models);
    }

    public List<ModelSpec> models() {
        return models;
    }

    public Optional<ModelSpec> find(String id) {
        return models.stream().filter(m -> m.id().equals(id)).findFirst();
    }

    /** The requested model if it may see the data, otherwise the first eligible model of the kind. */
    public ModelSpec route(ModelKind kind, @Nullable String requested, Classification classification) {
        if (requested != null) {
            ModelSpec model = find(requested).orElseThrow(() -> new ModelAccessException(
                    ModelAccessException.Code.UNKNOWN_MODEL, "Unknown model " + requested));
            if (model.kind() != kind) {
                throw new ModelAccessException(ModelAccessException.Code.WRONG_KIND,
                        "Model " + requested + " is not a " + kind.name().toLowerCase(Locale.ROOT) + " model");
            }
            if (!model.accepts(classification)) {
                throw new ModelAccessException(ModelAccessException.Code.MODEL_NOT_ALLOWED,
                        "Model " + requested + " may not process " + classification + " data");
            }
            return model;
        }
        return models.stream().filter(m -> m.kind() == kind && m.accepts(classification)).findFirst()
                .orElseThrow(() -> new ModelAccessException(ModelAccessException.Code.NO_ELIGIBLE_MODEL,
                        "No " + kind.name().toLowerCase(Locale.ROOT) + " model may process " + classification
                                + " data"));
    }

    static boolean isLocal(@Nullable String host, List<String> localHosts) {
        if (host == null) {
            return false;
        }
        String h = host.toLowerCase(Locale.ROOT);
        for (String pattern : localHosts) {
            String p = pattern.toLowerCase(Locale.ROOT).trim();
            if (p.startsWith(".") ? h.endsWith(p) && h.length() > p.length() : h.equals(p)) {
                return true;
            }
        }
        return false;
    }
}
