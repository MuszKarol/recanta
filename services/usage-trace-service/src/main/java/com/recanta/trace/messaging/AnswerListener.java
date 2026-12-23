package com.recanta.trace.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.EventEnvelope;
import com.recanta.commons.events.Topics;
import com.recanta.commons.outbox.InboxDeduplicator;
import com.recanta.contracts.events.AnswerReported;
import com.recanta.trace.chain.CitationRecorder;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class AnswerListener {

    private static final String CONSUMER = "usage-trace-service";
    private static final String REPORTED = "answer.reported";

    private final EventCodec codec;
    private final InboxDeduplicator inbox;
    private final CitationRecorder citations;

    AnswerListener(EventCodec codec, InboxDeduplicator inbox, CitationRecorder citations) {
        this.codec = codec;
        this.inbox = inbox;
        this.citations = citations;
    }

    @Transactional
    @KafkaListener(topics = Topics.ANSWER_REPORTED, groupId = CONSUMER)
    void onAnswer(String message) {
        EventEnvelope<AnswerReported> envelope = codec.decode(message, AnswerReported.class);
        if (REPORTED.equals(envelope.type()) && inbox.firstDelivery(CONSUMER, envelope.eventId())) {
            citations.record(envelope.payload());
        }
    }
}
