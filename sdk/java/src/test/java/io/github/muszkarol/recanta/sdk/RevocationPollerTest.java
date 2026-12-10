package io.github.muszkarol.recanta.sdk;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RevocationPollerTest {

    private final FakeRecanta server = new FakeRecanta();
    private final RecantaClient client = RecantaClient.builder(server.url())
            .tokens(TokenProvider.of("agent-token")).build();

    @AfterEach
    void stop() {
        server.close();
    }

    private static String revocation(String id, String status) {
        return """
                {"revocationId":"%s","recallId":"rcl_1","agentId":"support-bot","type":"LEAK","severity":"CRITICAL",
                 "documentId":"doc_1","versionIds":["ver_1"],"chunkIds":["chk_1","chk_2"],"replacementVersionId":null,
                 "issuedAt":"2026-12-01T09:10:00Z","ackDeadline":"2026-12-01T13:10:00Z","status":"%s",
                 "ackedAt":null,"removedCount":null}
                """.formatted(id, status);
    }

    @Test
    void handlesAcknowledgesAndAdvancesTheCursor() {
        server.on("GET", "/api/knowledge/revocations", 200,
                        "{\"items\":[" + revocation("rev_1", "ACKED") + "," + revocation("rev_2", "ISSUED") + "],"
                                + "\"nextCursor\":\"rev_2\"}")
                .on("GET", "/api/knowledge/revocations?since=rev_2", 200, "{\"items\":[],\"nextCursor\":\"rev_2\"}")
                .on("POST", "/api/knowledge/revocations/rev_2/ack", 200, revocation("rev_2", "ACKED"));
        List<String> removed = new ArrayList<>();
        CursorStore cursors = CursorStore.inMemory();
        var poller = new RevocationPoller(client, r -> {
            removed.addAll(r.chunkIds());
            return r.chunkIds().size();
        }, cursors, Duration.ofMinutes(1));

        assertThat(poller.pollOnce()).isEqualTo(1);

        assertThat(removed).containsExactly("chk_1", "chk_2");
        assertThat(server.calls("POST", "/api/knowledge/revocations/rev_2/ack").get(0).body())
                .isEqualTo("{\"removedCount\":2}");
        assertThat(cursors.load()).contains("rev_2");
    }

    @Test
    void keepsTheCursorWhenRemovalFails() {
        server.on("GET", "/api/knowledge/revocations?since=rev_0", 200,
                "{\"items\":[" + revocation("rev_1", "ISSUED") + "],\"nextCursor\":\"rev_1\"}");
        CursorStore cursors = CursorStore.inMemory();
        cursors.save("rev_0");
        var poller = new RevocationPoller(client, r -> {
            throw new IllegalStateException("vector store down");
        }, cursors, Duration.ofMinutes(1));

        assertThat(poller.pollOnce()).isZero();

        assertThat(cursors.load()).contains("rev_0");
        assertThat(server.calls("POST", "/api/knowledge/revocations/rev_1/ack")).isEmpty();
    }

    @Test
    void fileCursorSurvivesRestarts(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("state/revocations.cursor");
        CursorStore.file(file).save("rev_7");

        assertThat(CursorStore.file(file).load()).contains("rev_7");
        assertThat(Files.readString(file)).isEqualTo("rev_7");
        assertThat(CursorStore.file(dir.resolve("missing")).load()).isEmpty();
    }
}
