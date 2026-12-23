package io.github.muszkarol.recanta.recall.application.port.out;

import io.github.muszkarol.recanta.recall.domain.Approval;
import io.github.muszkarol.recanta.recall.domain.Recall;

/** Starts and signals the recall workflow; human decisions reach it only through here. */
public interface RecallWorkflows {

    void start(Recall recall);

    void approve(String recallId, Approval approval);

    void cancel(String recallId, String actorId, String reason);

    void approveNotifications(String recallId, Approval approval);

    void revocationAcked(String recallId, String revocationId);

    void close(String recallId, String actorId, String reason);
}
