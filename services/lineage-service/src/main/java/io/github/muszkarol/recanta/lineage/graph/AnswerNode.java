package io.github.muszkarol.recanta.lineage.graph;

import io.github.muszkarol.recanta.contracts.model.Delivery;
import io.github.muszkarol.recanta.contracts.model.Recipient;
import java.time.Instant;
import java.util.List;

public record AnswerNode(
        String answerId,
        String agentId,
        String subjectId,
        Instant reportedAt,
        List<String> requestIds,
        List<String> citedChunkIds,
        List<Recipient> recipients,
        List<Delivery> deliveries) {

    public AnswerNode {
        requestIds = List.copyOf(requestIds);
        citedChunkIds = List.copyOf(citedChunkIds);
        recipients = List.copyOf(recipients);
        deliveries = List.copyOf(deliveries);
    }
}
