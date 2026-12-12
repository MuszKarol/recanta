package io.github.muszkarol.recanta.sdk.model;

import java.util.List;

/**
 * What came out of one or more retrievals. By default only the SHA-256 of the answer text is sent.
 *
 * @param requestIds    retrievals the answer was built from, at most 50
 * @param answerHash    lowercase hex SHA-256 of the answer text
 * @param citedChunkIds chunks the answer cites; must come from those retrievals
 * @param question      the question, sent only when the tenant stores answer content; may be null
 * @param answer        the answer text, sent only when the tenant stores answer content; may be null
 */
public record AnswerReport(List<String> requestIds, String answerHash, List<String> citedChunkIds,
        List<Recipient> recipients, List<Delivery> deliveries, String question, String answer) {

    public AnswerReport {
        requestIds = List.copyOf(requestIds);
        citedChunkIds = citedChunkIds == null ? List.of() : List.copyOf(citedChunkIds);
        recipients = recipients == null ? List.of() : List.copyOf(recipients);
        deliveries = deliveries == null ? List.of() : List.copyOf(deliveries);
    }

    public AnswerReport(List<String> requestIds, String answerHash, List<String> citedChunkIds,
            List<Recipient> recipients, List<Delivery> deliveries) {
        this(requestIds, answerHash, citedChunkIds, recipients, deliveries, null, null);
    }
}
