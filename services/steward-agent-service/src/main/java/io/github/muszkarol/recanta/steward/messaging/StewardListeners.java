package io.github.muszkarol.recanta.steward.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentPiiProcessed;
import io.github.muszkarol.recanta.contracts.events.RecallStateChanged;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import io.github.muszkarol.recanta.steward.proposal.ChangeReviews;
import io.github.muszkarol.recanta.steward.proposal.Outcome;
import io.github.muszkarol.recanta.steward.proposal.ProactiveRecall;
import io.github.muszkarol.recanta.steward.text.VersionTexts;
import java.net.URI;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class StewardListeners {

    private static final String GROUP = "steward-agent-service";

    private final EventCodec codec;
    private final VersionTexts texts;
    private final ProactiveRecall proactive;
    private final ChangeReviews reviews;

    StewardListeners(EventCodec codec, VersionTexts texts, ProactiveRecall proactive, ChangeReviews reviews) {
        this.codec = codec;
        this.texts = texts;
        this.proactive = proactive;
        this.reviews = reviews;
    }

    @KafkaListener(topics = Topics.DOCUMENT_PII_PROCESSED, groupId = GROUP)
    void onPiiProcessed(String message) {
        DocumentPiiProcessed e = codec.decode(message, DocumentPiiProcessed.class).payload();
        texts.remember(e.tenantId(), e.versionId(), e.documentId(), URI.create(e.anonymizedObjectUri()));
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
            case "APPROVED" -> reviews.decide(e.tenantId(), e.recallId(), Outcome.ACCEPTED, e.changedAt());
            case "CANCELLED" -> reviews.decide(e.tenantId(), e.recallId(), Outcome.REJECTED, e.changedAt());
            default -> { }
        }
    }
}
