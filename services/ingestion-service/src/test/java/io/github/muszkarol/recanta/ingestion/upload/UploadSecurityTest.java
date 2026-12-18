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
import io.github.muszkarol.recanta.ingestion.IngestionProperties;
import io.github.muszkarol.recanta.ingestion.upload.IngestionException.Reason;
import io.github.muszkarol.recanta.ingestion.upload.UploadService.UploadRequest;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

@Tag("extended")
@Tag("security")
class UploadSecurityTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-23T09:00:00Z"), ZoneOffset.UTC);
    private final InMemoryUploadStore store = new InMemoryUploadStore();
    private final InMemoryObjectStorage storage = new InMemoryObjectStorage();
    private final InMemoryRelations relations = new InMemoryRelations(clock);
    private final List<EventEnvelope<?>> events = new ArrayList<>();
    private final ContentInspector inspector = new ContentInspector();
    private final UploadService service = new UploadService(store, storage, relations, inspector,
            (topic, e) -> events.add(e), e -> { }, new IngestionProperties(null, null), clock);
    private final CallerContext editor =
            new CallerContext("acme", "editor-1", null, "console", null, null, null, Set.of());

    @BeforeEach
    void grantEditor() {
        relations.write(List.of(RelationTuple.of(user("editor-1"), "editor", space("spc_1"))));
    }

    private static byte[] hex(String value) {
        return HexFormat.of().parseHex(value);
    }

    private static byte[] zip(String... entriesAndContents) {
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            for (int i = 0; i < entriesAndContents.length; i += 2) {
                zip.putNextEntry(new ZipEntry(entriesAndContents[i]));
                zip.write(ascii(entriesAndContents[i + 1]));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    private static byte[] ascii(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    static Stream<Arguments> disguisedExecutables() {
        byte[] elf = hex("7f454c4602010100000000000000000002003e00010000000000000000000000");
        byte[] pe = ascii("MZ\u0090\u0000\u0003\u0000\u0000\u0000\u0004\u0000\u0000\u0000This program cannot be run");
        byte[] classFile = hex("cafebabe0000004100");
        byte[] macho = hex("cffaedfe0700000103000000");
        byte[] zip = zip("payload.exe", "MZ");
        byte[] jar = zip("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\nMain-Class: Evil\n");
        byte[] halfDocx = zip("[Content_Types].xml", "<Types/>", "payload.exe", "MZ");
        byte[] halfOdt = zip("mimetype", "application/vnd.oasis.opendocument.text");
        byte[] gzip = hex("1f8b0800000000000003");
        byte[] sevenZip = hex("377abcaf271c0004");
        byte[] rar = hex("526172211a070100");
        byte[] shell = ascii("#!/bin/sh\nrm -rf / --no-preserve-root\n");
        byte[] svg = ascii("<?xml version=\"1.0\"?><svg xmlns=\"http://www.w3.org/2000/svg\">"
                + "<script>alert(document.domain)</script></svg>");
        byte[] wasm = hex("0061736d01000000");
        byte[] sqlite = ascii("SQLite format 3\u0000");
        return Stream.of(
                Arguments.of("report.pdf", elf), Arguments.of("notes.txt", elf), Arguments.of("scan.png", elf),
                Arguments.of("report.pdf", pe), Arguments.of("policy.docx", pe), Arguments.of("Policy.PDF", pe),
                Arguments.of("report.pdf", classFile), Arguments.of("photo.jpg", macho),
                Arguments.of("data.csv", gzip), Arguments.of("data.csv", sevenZip), Arguments.of("data.csv", rar),
                Arguments.of("policy.docx", zip), Arguments.of("policy.odt", zip), Arguments.of("policy.docx", jar),
                Arguments.of("policy.docx", halfDocx), Arguments.of("policy.odt", halfOdt),
                Arguments.of("policy.docx", hex("504b0304140000000800")),
                Arguments.of("handbook.pdf", wasm), Arguments.of("table.csv", sqlite),
                Arguments.of("image.png", svg), Arguments.of("image.svg", svg), Arguments.of("readme.md", svg),
                Arguments.of("run.sh", shell), Arguments.of("notes.pdf", shell));
    }

    @ParameterizedTest
    @MethodSource("disguisedExecutables")
    void refusesBinariesWhateverTheFilenameClaims(String filename, byte[] content) {
        assertThatThrownBy(() -> service.newDocument(editor, "spc_1", new UploadRequest(filename, content, "",
                List.of()))).isInstanceOfSatisfying(IngestionException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.UNSUPPORTED_TYPE));
        assertThat(events).isEmpty();
        assertThat(store.uploads.values()).isEmpty();
    }

    static Stream<Arguments> misnamedDocuments() {
        byte[] pdf = ascii("%PDF-1.7\n1 0 obj<<>>endobj\ntrailer<<>>\n%%EOF\n");
        byte[] png = hex("89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c489");
        byte[] jpeg = hex("ffd8ffe000104a46494600010100000100010000ffdb");
        return Stream.of(
                Arguments.of("virus.exe", pdf, "application/pdf"),
                Arguments.of("photo.png", pdf, "application/pdf"),
                Arguments.of("no-extension", pdf, "application/pdf"),
                Arguments.of("report.pdf.exe", png, "image/png"),
                Arguments.of("doc.pdf", jpeg, "image/jpeg"));
    }

    @ParameterizedTest
    @MethodSource("misnamedDocuments")
    void recordsTheTypeFoundInTheBytes(String filename, byte[] content, String expected) {
        Upload upload = service.newDocument(editor, "spc_1", new UploadRequest(filename, content, "", List.of()));

        assertThat(upload.contentType()).isEqualTo(expected);
    }

    @Test
    void acceptsOfficeContainersWithTheirRequiredEntries() {
        byte[] docx = zip("[Content_Types].xml", "<Types/>", "word/document.xml", "<w:document/>");
        byte[] odt = zip("mimetype", "application/vnd.oasis.opendocument.text", "content.xml", "<office/>");

        assertThat(inspector.detect(docx, "policy.docx"))
                .isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        assertThat(inspector.detect(odt, "policy.odt")).isEqualTo("application/vnd.oasis.opendocument.text");
    }

    @Test
    void readsNoNamesFromRandomOrTruncatedZips() {
        var random = new Random(42);
        byte[] docx = zip("[Content_Types].xml", "<Types/>", "word/document.xml", "<w:document/>");
        for (int i = 0; i < 2_000; i++) {
            byte[] noise = new byte[random.nextInt(200)];
            random.nextBytes(noise);
            assertThat(ZipDirectory.entryNames(noise)).isNotNull();
            byte[] cut = Arrays.copyOf(docx, random.nextInt(docx.length));
            assertThat(ZipDirectory.entryNames(cut)).isNotNull();
            byte[] flipped = docx.clone();
            flipped[random.nextInt(flipped.length)] ^= (byte) (1 << random.nextInt(8));
            assertThat(ZipDirectory.entryNames(flipped)).isNotNull();
        }
        assertThat(ZipDirectory.entryNames(docx)).containsExactlyInAnyOrder("[Content_Types].xml",
                "word/document.xml");
    }

    @ParameterizedTest
    @ValueSource(strings = {"../../etc/passwd", "..\\..\\windows\\system32\\config", "/abs/path.txt",
            "C:\\Users\\x\\a.txt", "a/../../b.txt", ".hidden", "..", ".", "...", "a\u0000.txt", "a\u202Etxt.exe",
            "%2e%2e%2fsecret.txt", "a b.txt", "\u0142\u00F3d\u017A.txt", "a:b.txt", "con.txt", "a*?<>|.txt",
            "\t\n.txt", "x/", "x\\", "//server/share/a.txt", "file:///etc/passwd"})
    void neverLetsAFilenameShapeTheStorageKey(String filename) {
        String segment = UploadService.safe(filename);

        assertThat(segment).matches("[A-Za-z0-9._-]+").doesNotStartWith(".").doesNotContain("..");
    }

    @Test
    void storesUploadsUnderTheCallersTenantOnly() {
        CallerContext other = new CallerContext("globex", "editor-1", null, "console", null, null, null, Set.of());
        relations.write(List.of(RelationTuple.of(user("editor-1"), "editor", space("spc_2"))));

        Upload upload = service.newDocument(other, "spc_2",
                new UploadRequest("../acme/doc.txt", ascii("Hello"), "", List.of()));

        assertThat(upload.tenantId()).isEqualTo("globex");
        assertThat(upload.rawUri().toString()).contains("/globex/").doesNotContain("/acme/");
    }

    @Test
    void refusesCallersWithoutTheEditorRelation() {
        CallerContext viewer = new CallerContext("acme", "viewer-1", null, "console", null, null, null, Set.of());

        assertThatThrownBy(() -> service.newDocument(viewer, "spc_1",
                new UploadRequest("a.txt", ascii("Hello"), "", List.of())))
                .isInstanceOfSatisfying(IngestionException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.FORBIDDEN));
        assertThat(store.uploads.values()).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"a\u0000b.txt", "line\nbreak.txt", "bell\u0007.txt", "del\u007F.txt"})
    void refusesFilenamesWithControlCharactersBeforeStoringAnything(String filename) {
        assertThatThrownBy(() -> service.newDocument(editor, "spc_1",
                new UploadRequest(filename, ascii("Hello"), "", List.of())))
                .isInstanceOfSatisfying(IngestionException.class,
                        e -> assertThat(e.reason()).isEqualTo(Reason.INVALID));
        assertThat(storage.size()).isZero();
        assertThat(store.uploads.values()).isEmpty();
    }

    @Test
    void refusesFilenamesAndTitlesTooLongToStoreBeforeStoringAnything() {
        UploadRequest longName = new UploadRequest("a".repeat(252) + ".txt", ascii("Hello"), "", List.of());
        UploadRequest longTitle = new UploadRequest("a.txt", ascii("Hello"), "t".repeat(501), List.of());
        UploadRequest nulTitle = new UploadRequest("a.txt", ascii("Hello"), "a\u0000b", List.of());

        for (UploadRequest request : List.of(longName, longTitle, nulTitle)) {
            assertThatThrownBy(() -> service.newDocument(editor, "spc_1", request))
                    .isInstanceOfSatisfying(IngestionException.class,
                            e -> assertThat(e.reason()).isEqualTo(Reason.INVALID));
        }
        assertThat(storage.size()).isZero();
        assertThat(store.uploads.values()).isEmpty();
    }

    @Test
    void acceptsTheLongestStorableNames() {
        Upload upload = service.newDocument(editor, "spc_1",
                new UploadRequest("a".repeat(251) + ".txt", ascii("Hello"), "t".repeat(500), List.of()));

        assertThat(upload.filename()).hasSize(255);
        assertThat(upload.title()).hasSize(500);
    }
}
