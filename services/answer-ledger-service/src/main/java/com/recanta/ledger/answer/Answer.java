package com.recanta.ledger.answer;

import com.recanta.contracts.model.Delivery;
import com.recanta.contracts.model.Recipient;
import java.time.Instant;
import java.util.List;

public record Answer(
        String answerId,
        String tenantId,
        String subjectId,
        String agentId,
        String answerHash,
        List<String> requestIds,
        List<String> citedChunkIds,
        boolean citationOutsideRetrieval,
        List<Recipient> recipients,
        List<Delivery> deliveries,
        String receipt,
        Instant reportedAt) {

    public Answer {
        requestIds = List.copyOf(requestIds);
        citedChunkIds = List.copyOf(citedChunkIds);
        recipients = List.copyOf(recipients);
        deliveries = List.copyOf(deliveries);
    }
}
