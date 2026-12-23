package io.github.muszkarol.recanta.indexing;

import io.github.muszkarol.recanta.commons.context.Classification;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.storage.InMemoryObjectStorage;
import io.github.muszkarol.recanta.contracts.events.DocumentApproved;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.VersionIndexed;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.indexing.chunking.RecursiveChunker;
import io.github.muszkarol.recanta.indexing.embedding.Embedder;
import io.github.muszkarol.recanta.indexing.index.ChunkIndex;
import io.github.muszkarol.recanta.indexing.index.IndexedChunk;
import io.github.muszkarol.recanta.indexing.index.PointStatus;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class IndexingServiceTest {

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");

    static class MemoryIndex implements ChunkIndex {
        final Map<String, IndexedChunk> points = new LinkedHashMap<>();
        final Map<String, PointStatus> status = new LinkedHashMap<>();

        @Override
        public void upsert(List<IndexedChunk> chunks) {
            chunks.forEach(c -> {
                points.put(c.chunkId(), c);
                status.put(c.chunkId(), c.status());
            });
        }

        @Override
        public int countForVersion(String tenantId, String versionId) {
            return (int) points.values().stream().filter(c -> c.versionId().equals(versionId)).count();
        }

        @Override
        public int setStatusForVersions(String tenantId, Collection<String> versionIds, PointStatus s) {
            int n = 0;
            for (IndexedChunk c : points.values()) {
                if (versionIds.contains(c.versionId()) && status.get(c.chunkId()) != PointStatus.RECALLED) {
                    status.put(c.chunkId(), s);
                    n++;
                }
            }
            return n;
        }

        @Override
        public int setStatusForChunks(String tenantId, Collection<String> chunkIds, PointStatus s) {
            int n = 0;
            for (String id : chunkIds) {
                if (status.containsKey(id) && status.get(id) != PointStatus.RECALLED) {
                    status.put(id, s);
                    n++;
                }
            }
            return n;
        }
    }

    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();
    private final MemoryIndex index = new MemoryIndex();
    private final List<EventEnvelope<?>> events = new ArrayList<>();
    private final List<Classification> embeddedAt = new ArrayList<>();
    private final Embedder embedder = new Embedder() {
        @Override
        public List<float[]> embed(List<String> texts, Classification classification) {
            embeddedAt.add(classification);
            return texts.stream().map(t -> new float[] {t.length(), 1f, 0f}).toList();
        }

        @Override
        public String modelName() {
            return "fake";
        }

        @Override
        public int dimensions() {
            return 3;
        }
    };
    private final IndexingService service = new IndexingService(storage, new RecursiveChunker(120, 10), embedder,
            index, (topic, e) -> events.add(e), 2, Clock.fixed(T0, ZoneOffset.UTC));

    private DocumentApproved approved(String versionId, String text) {
        URI uri = storage.put("recanta-anonymized", "acme/doc_1/" + versionId + ".txt",
                text.getBytes(StandardCharsets.UTF_8), "text/plain");
        return new DocumentApproved("acme", "spc_1", "doc_1", versionId, null, true, T0, 1, uri.toString(), "Zwroty");
    }

    @Test
    void indexesChunksWithPayloadAndReportsSubjects() {
        service.index(approved("ver_ABC", """
                Klient [PESEL:tok_aaaaaaaaaaaaaaaaaaaa] zgłosił reklamację dotyczącą zamówienia.

                Druga część dokumentu opisuje procedurę zwrotu towaru w sklepie internetowym oraz terminy.

                Kontakt: [EMAIL:tok_bbbbbbbbbbbbbbbbbbbb], firma [NIP:tok_cccccccccccccccccccc].
                """));

        assertThat(index.points).hasSize(3).containsKey("chk_ABC_000");
        assertThat(index.points.values()).allSatisfy(c -> {
            assertThat(c.status()).isEqualTo(PointStatus.INDEXED);
            assertThat(c.classification()).isEqualTo(1);
            assertThat(c.spaceId()).isEqualTo("spc_1");
        });
        assertThat(embeddedAt).isNotEmpty().containsOnly(Classification.INTERNAL);
        var indexed = (VersionIndexed) events.getFirst().payload();
        assertThat(indexed.chunkIds()).containsExactly("chk_ABC_000", "chk_ABC_001", "chk_ABC_002");
        assertThat(indexed.subjectTokensByChunk()).containsOnlyKeys("chk_ABC_000", "chk_ABC_002");
        assertThat(indexed.subjectTokensByChunk().get("chk_ABC_002")).containsExactly("tok_bbbbbbbbbbbbbbbbbbbb");
    }

    @Test
    void redeliveredApprovalDoesNotReindex() {
        DocumentApproved event = approved("ver_ABC", "Krótki dokument.");
        service.index(event);
        service.index(event);

        assertThat(events).hasSize(1);
    }

    @Test
    void publicationAndRecallMoveStatuses() {
        service.index(approved("ver_1", "Wersja pierwsza."));
        service.index(approved("ver_2", "Wersja druga."));

        service.published(new VersionPublished("acme", "spc_1", "doc_1", "ver_1", null, 1, T0));
        service.published(new VersionPublished("acme", "spc_1", "doc_1", "ver_2", "ver_1", 1, T0));
        assertThat(index.status).containsEntry("chk_1_000", PointStatus.ARCHIVED)
                .containsEntry("chk_2_000", PointStatus.PUBLISHED);

        int changed = service.recalled(new KnowledgeRecalled("acme", "rcl_1", RecallType.OUTDATED, Severity.MEDIUM,
                List.of("doc_1"), List.of("ver_1"), List.of(), "ver_2", false, List.of(), "outdated", T0));

        assertThat(changed).isEqualTo(1);
        assertThat(index.status).containsEntry("chk_1_000", PointStatus.RECALLED);
        service.published(new VersionPublished("acme", "spc_1", "doc_1", "ver_1", null, 1, T0));
        assertThat(index.status).containsEntry("chk_1_000", PointStatus.RECALLED);
    }
}
