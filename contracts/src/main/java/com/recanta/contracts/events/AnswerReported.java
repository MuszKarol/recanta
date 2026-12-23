package com.recanta.contracts.events;

import com.recanta.contracts.model.Caller;
import com.recanta.contracts.model.Delivery;
import com.recanta.contracts.model.Recipient;
import java.time.Instant;
import java.util.List;

public record AnswerReported(
        String answerId,
        Instant reportedAt,
        Caller caller,
        List<String> requestIds,
        String answerHash,
        List<String> citedChunkIds,
        List<Recipient> recipients,
        List<Delivery> deliveries,
        boolean citationOutsideRetrieval) {

    public AnswerReported {
        requestIds = List.copyOf(requestIds);
        citedChunkIds = List.copyOf(citedChunkIds);
        recipients = List.copyOf(recipients);
        deliveries = List.copyOf(deliveries);
    }
}
