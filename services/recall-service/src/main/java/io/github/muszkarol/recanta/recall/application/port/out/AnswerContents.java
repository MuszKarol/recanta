package io.github.muszkarol.recanta.recall.application.port.out;

import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/** Stored question and answer text in answer-ledger-service, readable by this service for remediation. */
public interface AnswerContents {

    record Stored(String answerId, @Nullable String question, String answer, String subjectId, String agentId,
            @Nullable String userId, @Nullable String purpose, List<String> citedChunkIds) {

        public Stored {
            citedChunkIds = citedChunkIds == null ? List.of() : List.copyOf(citedChunkIds);
        }
    }

    /** Empty when the tenant stores no content for the answer or its retention passed. */
    Optional<Stored> content(String tenantId, String answerId, String purpose);
}
