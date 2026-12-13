package io.github.muszkarol.recanta.sdk;

import io.github.muszkarol.recanta.sdk.model.AnswerReceipt;
import io.github.muszkarol.recanta.sdk.model.AnswerReport;
import io.github.muszkarol.recanta.sdk.model.ChunkResult;
import io.github.muszkarol.recanta.sdk.model.Delivery;
import io.github.muszkarol.recanta.sdk.model.Recipient;
import io.github.muszkarol.recanta.sdk.model.SearchRequest;
import io.github.muszkarol.recanta.sdk.model.SearchResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Tracks the retrievals behind one answer and reports it, so a later recall can reach the people who received
 * it. Searches through the session; then call {@link #report} once the answer is ready.
 */
public final class AnswerSession {

    static final int MAX_REQUESTS = 50;

    private final RecantaClient client;
    private final List<String> requestIds = new ArrayList<>();
    private final Set<String> retrievedChunks = new LinkedHashSet<>();

    AnswerSession(RecantaClient client) {
        this.client = client;
    }

    public synchronized SearchResponse search(SearchRequest request) {
        if (requestIds.size() >= MAX_REQUESTS) {
            throw new IllegalStateException("One answer can draw on at most " + MAX_REQUESTS + " retrievals");
        }
        SearchResponse response = client.search(request);
        requestIds.add(response.requestId());
        for (ChunkResult result : response.results()) {
            retrievedChunks.add(result.citation().chunkId());
        }
        return response;
    }

    public SearchResponse search(String query) {
        return search(SearchRequest.of(query));
    }

    public synchronized List<String> requestIds() {
        return List.copyOf(requestIds);
    }

    /**
     * Reports the answer. Only its SHA-256 leaves the agent. Citations must come from this session's
     * retrievals; anything else would hide where the answer came from.
     */
    public synchronized AnswerReceipt report(String answer, Collection<String> citedChunkIds,
            List<Recipient> recipients, List<Delivery> deliveries) {
        if (requestIds.isEmpty()) {
            throw new IllegalStateException("Nothing was retrieved in this session");
        }
        List<String> unknown = citedChunkIds.stream().filter(id -> !retrievedChunks.contains(id)).toList();
        if (!unknown.isEmpty()) {
            throw new IllegalArgumentException("Cited chunks were not retrieved in this session: " + unknown);
        }
        return client.reportAnswer(new AnswerReport(requestIds, sha256(answer), List.copyOf(citedChunkIds),
                recipients, deliveries));
    }

    public AnswerReceipt report(String answer, Collection<String> citedChunkIds, Recipient recipient) {
        return report(answer, citedChunkIds, List.of(recipient), List.of());
    }

    static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
