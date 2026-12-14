package io.github.muszkarol.recanta.steward.screening;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** The local model's second look at an anonymized text. */
public interface ScreeningModel {

    /** Personal data the model still sees; {@code text} stays inside this service. */
    record Finding(String type, String text) {}

    record Metadata(@Nullable String summary, List<String> keywords, @Nullable String language,
            @Nullable Integer classification) {

        public Metadata {
            keywords = keywords == null ? List.of() : List.copyOf(keywords);
        }
    }

    List<Finding> residualPii(String tenantId, String text);

    Metadata metadata(String tenantId, String text);

    class ModelFailure extends RuntimeException {

        public ModelFailure(String message, @Nullable Throwable cause) {
            super(message, cause);
        }
    }
}
