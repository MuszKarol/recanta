package com.recanta.recall.adapter.in.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.Topics;
import com.recanta.contracts.events.RemediationApproved;
import com.recanta.recall.application.RemediationCorrections;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Redelivery is safe: each notification records its correction in the transaction that sends it. */
@Component
@ConditionalOnExpression("'${recanta.recall.remediation.steward-url:}' != ''")
class RemediationListener {

    private final EventCodec codec;
    private final RemediationCorrections corrections;

    RemediationListener(EventCodec codec, RemediationCorrections corrections) {
        this.codec = codec;
        this.corrections = corrections;
    }

    @KafkaListener(topics = Topics.REMEDIATION_APPROVED, groupId = "recall-service")
    void onApproved(String message) {
        corrections.on(codec.decode(message, RemediationApproved.class).payload());
    }
}
