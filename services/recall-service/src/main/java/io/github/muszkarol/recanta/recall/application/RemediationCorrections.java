package io.github.muszkarol.recanta.recall.application;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.contracts.events.RemediationApproved;
import io.github.muszkarol.recanta.recall.application.port.out.Corrections;
import io.github.muszkarol.recanta.recall.application.port.out.NotificationDelivery;
import io.github.muszkarol.recanta.recall.application.port.out.RecallRepository;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Sends approved corrections to the people already told about a recall, each only the answers they received.
 * Every notification gets at most one correction; a failed send is retried when the event is redelivered.
 */
public class RemediationCorrections {

    private static final Logger log = LoggerFactory.getLogger(RemediationCorrections.class);
    private static final Set<NotificationStatus> DELIVERED = Set.of(NotificationStatus.QUEUED,
            NotificationStatus.SENT, NotificationStatus.READ);

    private final RecallRepository recalls;
    private final Corrections corrections;
    private final NotificationDelivery delivery;
    private final AuditClient audit;
    private final TransactionOperations tx;
    private final Clock clock;

    public RemediationCorrections(RecallRepository recalls, Corrections corrections, NotificationDelivery delivery,
            AuditClient audit, TransactionOperations tx, Clock clock) {
        this.recalls = recalls;
        this.corrections = corrections;
        this.delivery = delivery;
        this.audit = audit;
        this.tx = tx;
        this.clock = clock;
    }

    /** @return the number of corrections sent now */
    public int on(RemediationApproved event) {
        Recall recall = recalls.find(event.tenantId(), event.recallId()).orElse(null);
        if (recall == null) {
            log.warn("Remediation {} names unknown recall {}", event.runId(), event.recallId());
            return 0;
        }
        Corrections.Approved approved = corrections.approved(event.tenantId(), event.runId());
        if (!approved.recallId().equals(recall.recallId())) {
            throw new IllegalStateException("Remediation " + event.runId() + " belongs to another recall");
        }
        Map<String, String> texts = new LinkedHashMap<>();
        approved.corrections().forEach(c -> texts.put(c.answerId(), c.text()));
        int sent = 0;
        for (Notification n : recalls.notifications(recall.recallId())) {
            List<String> answers = n.answerIds().stream().filter(texts::containsKey).toList();
            if (!DELIVERED.contains(n.status()) || answers.isEmpty()) {
                continue;
            }
            String body = format(answers, texts);
            Instant now = clock.instant();
            Boolean done = tx.execute(status -> {
                if (!recalls.markCorrected(n, event.runId(), answers, now)) {
                    return false;
                }
                delivery.correct(recall, n, body);
                return true;
            });
            if (Boolean.TRUE.equals(done)) {
                sent++;
                audit.record(new AuditEvent(now, recall.tenantId(), "SYSTEM", "recall-service",
                        "notification.correction_sent", "notification", n.notificationId(), "OK", null,
                        Map.of("recallId", recall.recallId(), "runId", event.runId(),
                                "answers", Integer.toString(answers.size()))));
            }
        }
        return sent;
    }

    private static String format(List<String> answers, Map<String, String> texts) {
        StringBuilder out = new StringBuilder();
        for (String answerId : answers) {
            if (!out.isEmpty()) {
                out.append("\n\n");
            }
            out.append("Answer ").append(answerId).append(":\n").append(texts.get(answerId).strip());
        }
        return out.toString();
    }
}
