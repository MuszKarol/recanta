package io.github.muszkarol.recanta.retrieval.adapter.in.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.outbox.InboxDeduplicator;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationOverdue;
import io.github.muszkarol.recanta.contracts.events.SpaceStatusChanged;
import io.github.muszkarol.recanta.retrieval.application.AllowedSpacesCache;
import io.github.muszkarol.recanta.retrieval.application.ContainmentService;
import io.github.muszkarol.recanta.retrieval.application.GrantService;
import java.util.function.Consumer;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class RetrievalEventListener {

    private static final String CONSUMER = "retrieval-service";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final ContainmentService containment;
    private final AllowedSpacesCache cache;
    private final GrantService grants;

    RetrievalEventListener(EventCodec codec, InboxDeduplicator inbox, ContainmentService containment,
            AllowedSpacesCache cache, GrantService grants) {
        this.codec = codec;
        this.inbox = inbox;
        this.containment = containment;
        this.cache = cache;
        this.grants = grants;
    }

    @Transactional
    @KafkaListener(topics = Topics.REVOCATION_OVERDUE, groupId = CONSUMER)
    void onRevocationOverdue(String message) {
        handle(message, RevocationOverdue.class, grants::suspendForOverdueRevocation);
    }

    @Transactional
    @KafkaListener(topics = Topics.REVOCATION_ACKED, groupId = CONSUMER)
    void onRevocationAcked(String message) {
        handle(message, RevocationAcked.class, grants::reinstateAfterAck);
    }

    @Transactional
    @KafkaListener(topics = Topics.KNOWLEDGE_RECALLED, groupId = CONSUMER)
    void onRecalled(String message) {
        handle(message, KnowledgeRecalled.class, containment::onRecalled);
    }

    @Transactional
    @KafkaListener(topics = Topics.SPACE_STATUS_CHANGED, groupId = CONSUMER)
    void onSpaceStatus(String message) {
        handle(message, SpaceStatusChanged.class, containment::onSpaceStatus);
    }

    /** Every pod has its own group, so a grant change clears the cache everywhere. */
    @KafkaListener(topics = Topics.GRANT_CHANGED, groupId = "${recanta.retrieval.cache-group}",
            properties = "auto.offset.reset=latest")
    void onGrantChanged(String message) {
        cache.invalidateAll();
    }

    private <T> void handle(String message, Class<T> type, Consumer<T> handler) {
        EventEnvelope<T> envelope = codec.decode(message, type);
        if (inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            handler.accept(envelope.payload());
        }
    }
}
