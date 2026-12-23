package io.github.muszkarol.recanta.recall.application.port.out;

import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public interface RecallRepository {

    void save(Recall recall);

    Optional<Recall> find(String tenantId, String recallId);

    /** Lookup by id alone, for workflow steps that run without a caller. */
    Optional<Recall> find(String recallId);

    List<Recall> list(String tenantId, @Nullable RecallStatus status, int limit);

    void save(Revocation revocation);

    Optional<Revocation> findRevocation(String tenantId, String revocationId);

    List<Revocation> revocations(String recallId);

    /** Revocations for one agent with an id after the cursor, oldest first; ids are time ordered. */
    List<Revocation> revocationsForAgent(String tenantId, String agentId, @Nullable String afterId, int limit);

    void save(Notification notification);

    Optional<Notification> findNotification(String notificationId);

    List<Notification> notifications(String recallId);

    /** False when the notification already had its correction. */
    boolean markCorrected(Notification n, String runId, List<String> answerIds, Instant at);

    /** An approved remediation, kept to correct notifications delivered after the approval. */
    record ApprovedRemediation(String tenantId, String recallId, String runId, List<String> answerIds) {

        public ApprovedRemediation {
            answerIds = List.copyOf(answerIds);
        }
    }

    /** False when the approval was already kept. */
    boolean saveApprovedRemediation(ApprovedRemediation approval, Instant at);

    /** Approvals with a delivered notification that shares an answer and has no correction yet. */
    List<ApprovedRemediation> remediationsToSend(int limit);
}
