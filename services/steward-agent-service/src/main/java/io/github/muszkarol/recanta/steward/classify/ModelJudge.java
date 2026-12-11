package io.github.muszkarol.recanta.steward.classify;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.steward.diff.Change;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A local model that decides whether wording changes alter what a reader should do or believe. */
public interface ModelJudge {

    record Judgement(boolean material, String justification) {}

    /** @throws ModelUnavailableException when no model can be asked */
    Judgement judge(String tenantId, Classification classification, List<Change> changes);

    class ModelUnavailableException extends RuntimeException {

        public ModelUnavailableException(String message, @Nullable Throwable cause) {
            super(message, cause);
        }
    }
}
