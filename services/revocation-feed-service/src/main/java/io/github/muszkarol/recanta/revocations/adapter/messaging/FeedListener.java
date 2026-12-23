package io.github.muszkarol.recanta.revocations.adapter.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.outbox.InboxDeduplicator;
import io.github.muszkarol.recanta.contracts.events.AgentChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationIssued;
import io.github.muszkarol.recanta.revocations.application.FeedProjector;
import java.util.function.Consumer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class FeedListener {

    private static final String CONSUMER = "revocation-feed-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final FeedProjector projector;

    FeedListener(EventCodec codec, InboxDeduplicator inbox, FeedProjector projector) {
        this.codec = codec;
        this.inbox = inbox;
        this.projector = projector;
    }

    @Transactional
    @KafkaListener(topics = Topics.AGENT_CHANGED, groupId = CONSUMER)
    void onAgentChanged(String message) {
        handle(message, AgentChanged.class, projector::on);
    }

    @Transactional
    @KafkaListener(topics = Topics.REVOCATION_ISSUED, groupId = CONSUMER)
    void onRevocationIssued(String message) {
        handle(message, RevocationIssued.class, projector::on);
    }

    @Transactional
    @KafkaListener(topics = Topics.REVOCATION_ACKED, groupId = CONSUMER)
    void onRevocationAcked(String message) {
        handle(message, RevocationAcked.class, projector::on);
    }

    private <T> void handle(String message, Class<T> type, Consumer<T> action) {
        EventEnvelope<T> envelope = codec.decode(message, type);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            action.accept(envelope.payload());
        }
    }
}
