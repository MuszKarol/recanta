package io.github.muszkarol.recanta.mcp;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** Wire types of the agent API, as in contracts/openapi/knowledge-api.yaml. */
public final class KnowledgeTypes {

    private KnowledgeTypes() {}

    public record SearchRequest(String query, @Nullable List<String> spaces, @Nullable Integer topK) {}

    public record Citation(String documentId, String versionId, String chunkId, @Nullable String spaceId,
            @Nullable String title, String catalogUrl) {}

    public record ChunkResult(String content, Citation citation, double score, int classification) {}

    public record SearchResponse(String requestId, List<ChunkResult> results) {}

    public record DocumentView(String documentId, String versionId, @Nullable String spaceId, String title,
            String content, int classification, String catalogUrl, String requestId) {}

    public record SpaceView(String spaceId, int maxClassification) {}

    public record Recipient(String subjectId, String type) {}

    public record Delivery(String channel, String target, String recipientId) {}

    public record AnswerReport(List<String> requestIds, String answerHash, List<String> citedChunkIds,
            @Nullable List<Recipient> recipients, @Nullable List<Delivery> deliveries, @Nullable String question,
            @Nullable String answer) {}

    public record AnswerReceipt(String answerId, String receipt, boolean citationOutsideRetrieval,
            @Nullable Boolean contentStored) {}

    public record Revocation(String revocationId, String recallId, String type, String severity, String documentId,
            List<String> versionIds, List<String> chunkIds, @Nullable String replacementVersionId, String issuedAt,
            String ackDeadline) {}

    public record RevocationPage(List<Revocation> items, @Nullable String nextCursor) {}
}
