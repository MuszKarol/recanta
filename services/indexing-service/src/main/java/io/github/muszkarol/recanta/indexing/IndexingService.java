package io.github.muszkarol.recanta.indexing;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.contracts.events.DocumentApproved;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.VersionIndexed;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import io.github.muszkarol.recanta.indexing.chunking.Chunk;
import io.github.muszkarol.recanta.indexing.chunking.RecursiveChunker;
import io.github.muszkarol.recanta.indexing.embedding.Embedder;
import io.github.muszkarol.recanta.indexing.index.ChunkIndex;
import io.github.muszkarol.recanta.indexing.index.IndexedChunk;
import io.github.muszkarol.recanta.indexing.index.PointStatus;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.transaction.annotation.Transactional;

/** Chunks and embeds approved versions, and keeps point statuses in step with publication and recalls. */
public class IndexingService {

    private static final Pattern SUBJECT_TOKEN =
            Pattern.compile("\\[(?:PESEL|ID_CARD|EMAIL|PHONE|PERSON):(tok_[0-9a-f]+)]");

    private final ObjectStorage storage;
    private final RecursiveChunker chunker;
    private final Embedder embedder;
    private final ChunkIndex index;
    private final DomainEventPublisher events;
    private final int batchSize;
    private final Clock clock;

    public IndexingService(ObjectStorage storage, RecursiveChunker chunker, Embedder embedder, ChunkIndex index,
            DomainEventPublisher events, int batchSize, Clock clock) {
        this.storage = storage;
        this.chunker = chunker;
        this.embedder = embedder;
        this.index = index;
        this.events = events;
        this.batchSize = batchSize;
        this.clock = clock;
    }

    public static String chunkId(String versionId, int position) {
        String suffix = versionId.startsWith("ver_") ? versionId.substring(4) : versionId;
        return "chk_%s_%03d".formatted(suffix, position);
    }

    @Transactional
    public void index(DocumentApproved e) {
        if (index.countForVersion(e.tenantId(), e.versionId()) > 0) {
            return;
        }
        String text = new String(storage.get(URI.create(e.anonymizedObjectUri())), StandardCharsets.UTF_8);
        List<Chunk> chunks = chunker.split(text);
        Instant now = clock.instant();
        List<String> chunkIds = new ArrayList<>();
        Map<String, List<String>> subjects = new LinkedHashMap<>();
        for (int from = 0; from < chunks.size(); from += batchSize) {
            List<Chunk> batch = chunks.subList(from, Math.min(chunks.size(), from + batchSize));
            List<float[]> vectors = embedder.embed(batch.stream().map(c -> e.title() + "\n" + c.text()).toList(),
                    Classification.ofLevel(e.classification()));
            List<IndexedChunk> points = new ArrayList<>();
            for (int i = 0; i < batch.size(); i++) {
                Chunk c = batch.get(i);
                String id = chunkId(e.versionId(), c.position());
                points.add(new IndexedChunk(id, e.tenantId(), e.spaceId(), e.documentId(), e.versionId(),
                        c.position(), e.classification(), PointStatus.INDEXED, "PSEUDONYMIZED", embedder.modelName(),
                        null, e.title(), c.text(), c.tokenCount(), vectors.get(i), now));
                chunkIds.add(id);
                List<String> tokens = subjectTokens(c.text());
                if (!tokens.isEmpty()) {
                    subjects.put(id, tokens);
                }
            }
            index.upsert(points);
        }
        var payload = new VersionIndexed(e.tenantId(), e.spaceId(), e.documentId(), e.versionId(), chunkIds,
                embedder.modelName(), now, subjects);
        events.publish(Topics.VERSION_INDEXED, EventEnvelope.of("version.indexed", e.tenantId(), null, payload, now));
    }

    @Transactional
    public void published(VersionPublished e) {
        index.setStatusForVersions(e.tenantId(), List.of(e.versionId()), PointStatus.PUBLISHED);
        if (e.previousVersionId() != null) {
            index.setStatusForVersions(e.tenantId(), List.of(e.previousVersionId()), PointStatus.ARCHIVED);
        }
    }

    @Transactional
    public int recalled(KnowledgeRecalled e) {
        return index.setStatusForVersions(e.tenantId(), e.versionIds(), PointStatus.RECALLED)
                + index.setStatusForChunks(e.tenantId(), e.chunkIds(), PointStatus.RECALLED);
    }

    static List<String> subjectTokens(String text) {
        List<String> tokens = new ArrayList<>();
        Matcher m = SUBJECT_TOKEN.matcher(text);
        while (m.find()) {
            if (!tokens.contains(m.group(1))) {
                tokens.add(m.group(1));
            }
        }
        return tokens;
    }
}
