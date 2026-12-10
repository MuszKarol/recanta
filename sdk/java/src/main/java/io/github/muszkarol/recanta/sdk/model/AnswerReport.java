package io.github.muszkarol.recanta.sdk.model;

import java.util.List;

/**
 * What came out of one or more retrievals. Only the SHA-256 of the answer text is sent.
 *
 * @param requestIds    retrievals the answer was built from, at most 50
 * @param answerHash    lowercase hex SHA-256 of the answer text
 * @param citedChunkIds chunks the answer cites; must come from those retrievals
 */
public record AnswerReport(List<String> requestIds, String answerHash, List<String> citedChunkIds,
        List<Recipient> recipients, List<Delivery> deliveries) {

    public AnswerReport {
        requestIds = List.copyOf(requestIds);
        citedChunkIds = citedChunkIds == null ? List.of() : List.copyOf(citedChunkIds);
        recipients = recipients == null ? List.of() : List.copyOf(recipients);
        deliveries = deliveries == null ? List.of() : List.copyOf(deliveries);
    }
}
