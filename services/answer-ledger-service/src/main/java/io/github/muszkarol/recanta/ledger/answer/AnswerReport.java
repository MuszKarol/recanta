package io.github.muszkarol.recanta.ledger.answer;

import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import java.util.List;

public record AnswerReport(List<String> requestIds, String answerHash, List<String> citedChunkIds,
        List<Recipient> recipients, List<Delivery> deliveries) {

    public AnswerReport {
        requestIds = List.copyOf(requestIds);
        citedChunkIds = List.copyOf(citedChunkIds);
        recipients = List.copyOf(recipients);
        deliveries = List.copyOf(deliveries);
    }
}
