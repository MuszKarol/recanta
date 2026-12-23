package io.github.muszkarol.recanta.steward.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.RecallStateChanged;
import io.github.muszkarol.recanta.contracts.events.ReviewDecisionMade;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import io.github.muszkarol.recanta.contracts.model.ReviewKind;
import io.github.muszkarol.recanta.steward.proposal.ChangeReviews;
import io.github.muszkarol.recanta.steward.proposal.Outcome;
import io.github.muszkarol.recanta.steward.proposal.ProactiveRecall;
import io.github.muszkarol.recanta.steward.remediation.Remediations;
import io.github.muszkarol.recanta.steward.screening.Screener;
import io.github.muszkarol.recanta.steward.text.VersionTexts;
import java.net.URI;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class StewardListeners {

    private static final String GROUP = "steward-agent-service";

    private final EventCodec codec;
    private final VersionTexts texts;
    private final ProactiveRecall proactive;
    private final ChangeReviews reviews;
    private final ObjectProvider<Remediations> remediations;
    private final ObjectProvider<Screener> screener;

    StewardListeners(EventCodec codec, VersionTexts texts, ProactiveRecall proactive, ChangeReviews reviews,
            ObjectProvider<Remediations> remediations, ObjectProvider<Screener> screener) {
        this.codec = codec;
        this.texts = texts;
        this.proactive = proactive;
        this.reviews = reviews;
        this.remediations = remediations;
        this.screener = screener;
    }

    @KafkaListener(topics = Topics.DOCUMENT_PII_PROCESSED, groupId = GROUP)
    void onPiiProcessed(String message) {
        DocumentPiiProcessed e = codec.decode(message, DocumentPiiProcessed.class).payload();
        texts.remember(e.tenantId(), e.versionId(), e.documentId(), URI.create(e.anonymizedObjectUri()));
        screener.ifAvailable(s -> s.on(e));
    }

    @KafkaListener(topics = Topics.VERSION_PUBLISHED, groupId = GROUP)
    void onPublished(String message) {
        proactive.onPublished(codec.decode(message, VersionPublished.class).payload());
    }

    /** The share of accepted proposals is the quality metric of the change classifier. */
    @KafkaListener(topics = {Topics.RECALL_APPROVED, Topics.RECALL_CLOSED}, groupId = GROUP)
    void onRecall(String message) {
        RecallStateChanged e = codec.decode(message, RecallStateChanged.class).payload();
        switch (e.status()) {
            case "APPROVED" -> {
                reviews.decide(e.tenantId(), e.recallId(), Outcome.ACCEPTED, e.changedAt());
                remediations.ifAvailable(r -> r.start(e.tenantId(), e.recallId(), e.type(), e.changedAt()));
            }
            case "CANCELLED" -> reviews.decide(e.tenantId(), e.recallId(), Outcome.REJECTED, e.changedAt());
            default -> { }
        }
    }

    @KafkaListener(topics = Topics.REVIEW_DECISION_MADE, groupId = GROUP)
    void onReviewDecision(String message) {
        ReviewDecisionMade d = codec.decode(message, ReviewDecisionMade.class).payload();
        if (d.kind() == ReviewKind.REMEDIATION) {
            remediations.ifAvailable(r -> r.onDecision(d));
        }
    }
}
