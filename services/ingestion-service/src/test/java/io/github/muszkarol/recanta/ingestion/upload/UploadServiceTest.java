package io.github.muszkarol.recanta.ingestion.upload;

import static io.github.muszkarol.recanta.commons.authz.RelationTuple.space;
import static io.github.muszkarol.recanta.commons.authz.RelationTuple.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.storage.InMemoryObjectStorage;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import io.github.muszkarol.recanta.ingestion.IngestionProperties;
import io.github.muszkarol.recanta.ingestion.upload.UploadService.UploadRequest;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class UploadServiceTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-23T09:00:00Z"), ZoneOffset.UTC);
    private final InMemoryUploadStore store = new InMemoryUploadStore();
    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();
    private final InMemoryRelations relations = new InMemoryRelations(clock);
    private final List<EventEnvelope<?>> events = new ArrayList<>();
    private final UploadService service = new UploadService(store, storage, relations, new ContentInspector(),
            (topic, e) -> events.add(e), e -> { }, new IngestionProperties(null, null), clock);

    private final CallerContext editor =
            new CallerContext("acme", "editor-1", null, "console", null, null, null, Set.of());

    @BeforeEach
    void grantEditor() {
        relations.write(List.of(RelationTuple.of(user("editor-1"), "editor", space("spc_1"))));
    }

    private static UploadRequest text(String content, String filename) {
        return new UploadRequest(filename, content.getBytes(StandardCharsets.UTF_8), "", List.of("faq"));
    }

    @Test
    void storesRawFileAndEmitsUploadedEvent() {
        Upload upload = service.newDocument(editor, "spc_1", text("Return policy: 30 days.", "returns.txt"));

        assertThat(upload.number()).isEqualTo(1);
        assertThat(upload.title()).isEqualTo("returns");
        assertThat(upload.contentType()).isEqualTo("text/plain");
        assertThat(storage.contains(upload.rawUri())).isTrue();
        var event = (DocumentUploaded) events.getFirst().payload();
        assertThat(event.versionId()).isEqualTo(upload.versionId());
        assertThat(event.tags()).containsExactly("faq");
    }

    @Test
    void newVersionIncrementsNumberAndRejectsUnchangedContent() {
        Upload first = service.newDocument(editor, "spc_1", text("v1", "a.txt"));

        Upload second = service.newVersion(editor, first.documentId(), text("v2", "a.txt"));

        assertThat(second.number()).isEqualTo(2);
        assertThat(second.title()).isEqualTo(first.title());
        assertThatThrownBy(() -> service.newVersion(editor, first.documentId(), text("v2", "a.txt")))
                .isInstanceOf(IngestionException.class)
                .extracting(e -> ((IngestionException) e).reason()).isEqualTo(IngestionException.Reason.UNCHANGED);
    }

    @Test
    void showsAnUploadOnlyToViewersOfItsSpace() {
        Upload upload = service.newDocument(editor, "spc_1", text("Return policy: 30 days.", "returns.txt"));
        relations.write(List.of(RelationTuple.of(user("viewer-1"), "viewer", space("spc_1"))));
        var viewer = new CallerContext("acme", "viewer-1", null, "console", null, null, null, Set.of());
        var outsider = new CallerContext("acme", "outsider", null, "console", null, null, null, Set.of());
        var otherTenant = new CallerContext("globex", "editor-1", null, "console", null, null, null, Set.of());

        assertThat(service.visible(editor, upload.versionId())).contains(upload);
        assertThat(service.visible(viewer, upload.versionId())).contains(upload);
        assertThat(service.visible(outsider, upload.versionId())).isEmpty();
        assertThat(service.visible(otherTenant, upload.versionId())).isEmpty();
        assertThat(service.visible(editor, "ver_missing")).isEmpty();
        assertThat(service.viewableSpaces(viewer)).containsExactly("spc_1");
        assertThat(service.viewableSpaces(outsider)).isEmpty();
    }

    @Test
    void viewerCannotUpload() {
        var viewer = new CallerContext("acme", "viewer-1", null, "console", null, null, null, Set.of());

        assertThatThrownBy(() -> service.newDocument(viewer, "spc_1", text("x", "a.txt")))
                .extracting(e -> ((IngestionException) e).reason()).isEqualTo(IngestionException.Reason.FORBIDDEN);
    }

    @Test
    void rejectsTypeDetectedFromContentEvenWithInnocentName() {
        byte[] elf = {0x7f, 'E', 'L', 'F', 2, 1, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0};

        assertThatThrownBy(() -> service.newDocument(editor, "spc_1", new UploadRequest("notes.txt", elf, "", List.of())))
                .extracting(e -> ((IngestionException) e).reason())
                .isEqualTo(IngestionException.Reason.UNSUPPORTED_TYPE);
    }

    @Test
    void sanitizesFilenamesUsedInObjectKeys() {
        assertThat(UploadService.safe("../../etc/passwd")).isEqualTo("passwd");
        assertThat(UploadService.safe("C:\\Users\\me\\Raport Q3.pdf")).isEqualTo("Raport_Q3.pdf");
        assertThat(UploadService.safe(".env")).isEqualTo("upload.bin");
        assertThat(UploadService.safe("zażółć.txt")).isEqualTo("za____.txt");
    }

    @Test
    void deletesTheRawFileWhenRecordingTheUploadFails() {
        UploadStore failing = new InMemoryUploadStore() {
            @Override
            public void save(Upload upload) {
                throw new IllegalStateException("database down");
            }
        };
        UploadService broken = new UploadService(failing, storage, relations, new ContentInspector(),
                (topic, e) -> events.add(e), e -> { }, new IngestionProperties(null, null), clock);

        assertThatThrownBy(() -> broken.newDocument(editor, "spc_1", text("Hello", "a.txt")))
                .hasMessage("database down");
        assertThat(storage.size()).isZero();
    }

    @Test
    void deletesTheRawFileWhenTheTransactionRollsBack() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            Upload upload = service.newDocument(editor, "spc_1", text("Hello", "a.txt"));
            assertThat(storage.contains(upload.rawUri())).isTrue();

            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

            assertThat(storage.contains(upload.rawUri())).isFalse();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void keepsTheRawFileWhenTheTransactionCommits() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            Upload upload = service.newDocument(editor, "spc_1", text("Hello", "a.txt"));

            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_COMMITTED));

            assertThat(storage.contains(upload.rawUri())).isTrue();
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }
}
