package io.github.muszkarol.recanta.retrieval.adapter.in.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.outbox.InboxDeduplicator;
import io.github.muszkarol.recanta.contracts.events.GrantChanged;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationOverdue;
import io.github.muszkarol.recanta.retrieval.application.GrantProjection;
import io.github.muszkarol.recanta.retrieval.application.GrantService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Grant events, handled by the MVP grant module or copied from grant-service, depending on where grants live. */
final class GrantEventListeners {

    private GrantEventListeners() {}

    @Component
    @ConditionalOnProperty(name = "recanta.retrieval.grants", havingValue = "embedded", matchIfMissing = true)
    static class Embedded {

        private final EventCodec codec;
        private final InboxDeduplicator inbox;
        private final GrantService grants;

        Embedded(EventCodec codec, InboxDeduplicator inbox, GrantService grants) {
            this.codec = codec;
            this.inbox = inbox;
            this.grants = grants;
        }

        @Transactional
        @KafkaListener(topics = Topics.REVOCATION_OVERDUE, groupId = RetrievalEventListener.CONSUMER)
        void onRevocationOverdue(String message) {
            EventEnvelope<RevocationOverdue> e = codec.decode(message, RevocationOverdue.class);
            if (inbox.firstDelivery(RetrievalEventListener.CONSUMER, e.eventId())) {
                grants.suspendForOverdueRevocation(e.payload());
            }
        }

        @Transactional
        @KafkaListener(topics = Topics.REVOCATION_ACKED, groupId = RetrievalEventListener.CONSUMER)
        void onRevocationAcked(String message) {
            EventEnvelope<RevocationAcked> e = codec.decode(message, RevocationAcked.class);
            if (inbox.firstDelivery(RetrievalEventListener.CONSUMER, e.eventId())) {
                grants.reinstateAfterAck(e.payload());
            }
        }
    }

    @Component
    @ConditionalOnProperty(name = "recanta.retrieval.grants", havingValue = "service")
    static class FromGrantService {

        private static final Logger log = LoggerFactory.getLogger(FromGrantService.class);

        private final EventCodec codec;
        private final GrantProjection projection;

        FromGrantService(EventCodec codec, GrantProjection projection) {
            this.codec = codec;
            this.projection = projection;
        }

        /** Applying a newer state is idempotent, so no inbox is needed; stale events lose on updated_at. */
        @Transactional
        @KafkaListener(topics = Topics.GRANT_CHANGED, groupId = RetrievalEventListener.CONSUMER)
        void onGrantChanged(String message) {
            EventEnvelope<GrantChanged> e = codec.decode(message, GrantChanged.class);
            if (!projection.on(e.payload())) {
                log.warn("grant.changed {} for {} has no terms and was not copied", e.eventId(),
                        e.payload().grantId());
            }
        }
    }
}
