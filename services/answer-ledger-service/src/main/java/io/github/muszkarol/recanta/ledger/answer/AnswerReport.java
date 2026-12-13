package io.github.muszkarol.recanta.ledger.answer;

import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import io.github.muszkarol.recanta.ledger.content.AnswerContent;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** @param content question and answer text; only accepted from tenants that store content */
public record AnswerReport(List<String> requestIds, String answerHash, List<String> citedChunkIds,
        List<Recipient> recipients, List<Delivery> deliveries, @Nullable AnswerContent content) {

    public AnswerReport {
        requestIds = List.copyOf(requestIds);
        citedChunkIds = List.copyOf(citedChunkIds);
        recipients = List.copyOf(recipients);
        deliveries = List.copyOf(deliveries);
    }

    public AnswerReport(List<String> requestIds, String answerHash, List<String> citedChunkIds,
            List<Recipient> recipients, List<Delivery> deliveries) {
        this(requestIds, answerHash, citedChunkIds, recipients, deliveries, null);
    }
}
