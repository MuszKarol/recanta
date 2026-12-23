package io.github.muszkarol.recanta.steward.remediation;

import io.github.muszkarol.recanta.commons.context.Classification;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** What a remediation run calls: recall-service for inputs, retrieval-service and model-gateway for new answers. */
public final class RemediationPorts {

    private RemediationPorts() {}

    /** {@code userId} is the user the agent acted for; null when the agent acted on its own. */
    public record Stored(@Nullable String question, String answer, String subjectId, String agentId,
            @Nullable String userId, @Nullable String purpose) {}

    public record Answer(String answerId, @Nullable Stored content) {}

    public record Inputs(String recallId, List<String> spaceIds, String replacementVersionId, List<Answer> answers,
            boolean truncated) {

        public Inputs {
            spaceIds = spaceIds == null ? List.of() : List.copyOf(spaceIds);
            answers = answers == null ? List.of() : List.copyOf(answers);
        }
    }

    /** The recall cannot be remediated, for example because it names no replacement version. */
    public static class NotRemediable extends RuntimeException {

        public NotRemediable(String message) {
            super(message);
        }
    }

    /** The original caller may no longer search the replacement. */
    public static class Denied extends RuntimeException {

        public Denied(String message) {
            super(message);
        }

        public Denied(String message, Throwable cause) {
            super(message, cause);
        }
    }

    public interface RecallInputs {

        Inputs inputs(String tenantId, String recallId);
    }

    public record Chunk(String chunkId, String content, int classification) {}

    public interface Simulator {

        /** Chunks of the given versions the original caller may read now, best first. */
        List<Chunk> search(String tenantId, Stored original, List<String> versionIds, String reason);
    }

    public record Comparison(boolean changed, String justification) {}

    public interface AnswerWriter {

        String answer(String tenantId, Classification classification, String question, List<Chunk> chunks);

        /** Whether the new answer tells the reader something different from the old one. */
        Comparison compare(String tenantId, Classification classification, String question, String original,
                String corrected);
    }

    /** A model call that failed; the item is assessed by rules or marked failed. */
    public static class ModelFailure extends RuntimeException {

        public ModelFailure(String message, @Nullable Throwable cause) {
            super(message, cause);
        }
    }
}
