package io.github.muszkarol.recanta.ingestion.connector;

import static io.github.muszkarol.recanta.commons.authz.RelationTuple.space;
import static io.github.muszkarol.recanta.commons.authz.RelationTuple.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties.Connection;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorService.ConnectionView;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorService.NewSource;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorService.SourceChange;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ConnectorServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-01T08:00:00Z");

    private final Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
    private final InMemorySourceStore store = new InMemorySourceStore();
    private final InMemoryRelations relations = new InMemoryRelations(clock);
    private final List<AuditEvent> audit = new ArrayList<>();
    private final ConnectorProperties props = new ConnectorProperties(Map.of(
            "files", new Connection(ConnectorKind.S3, URI.create("http://minio:9000"), null, "docs", "key", "secret",
                    Set.of("acme")),
            "globex-files", new Connection(ConnectorKind.S3, URI.create("http://minio:9000"), null, "g", null, null,
                    Set.of("globex")),
            "wiki", new Connection(ConnectorKind.CONFLUENCE, URI.create("https://wiki.example"), null, null, null,
                    null, Set.of("acme"))),
            null, null, null, null);
    private final ConnectorService service = new ConnectorService(store, List.of(new FakeConnector()), relations,
            audit::add, props, clock);

    private final CallerContext editor = caller("editor-1");
    private final CallerContext viewer = caller("viewer-1");

    private static CallerContext caller(String subject) {
        return new CallerContext("acme", subject, null, "console", null, null, null, Set.of());
    }

    @BeforeEach
    void grant() {
        relations.write(List.of(RelationTuple.of(user("editor-1"), "editor", space("spc_1")),
                RelationTuple.of(user("editor-2"), "editor", space("spc_1"))));
    }

    @Test
    void listsOnlyConnectionsOfTheTenantWithAnInstalledConnector() {
        assertThat(service.connections(editor)).containsExactly(new ConnectionView("files", ConnectorKind.S3));
    }

    @Test
    void anEditorCreatesASourceThatIsDueAtOnce() {
        Source source = service.create(editor, "spc_1", new NewSource(" Policies ", "files", "policies/", 60));

        assertThat(source.name()).isEqualTo("Policies");
        assertThat(source.ownerId()).isEqualTo("editor-1");
        assertThat(source.kind()).isEqualTo(ConnectorKind.S3);
        assertThat(source.nextSyncAt()).isEqualTo(T0);
        assertThat(audit).extracting(AuditEvent::action).containsExactly("connector.source.created");
    }

    @Test
    void rejectsUnknownOrForeignConnectionsBadScopesAndIntervals() {
        assertThatThrownBy(() -> service.create(editor, "spc_1", new NewSource("x", "globex-files", "", 60)))
                .hasMessageContaining("Unknown connection");
        assertThatThrownBy(() -> service.create(editor, "spc_1", new NewSource("x", "nope", "", 60)))
                .hasMessageContaining("Unknown connection");
        assertThatThrownBy(() -> service.create(editor, "spc_1", new NewSource("x", "files", "../etc", 60)))
                .hasMessageContaining("bad scope");
        assertThatThrownBy(() -> service.create(editor, "spc_1", new NewSource("x", "files", "", 5)))
                .hasMessageContaining("between 15 and");
        assertThatThrownBy(() -> service.create(editor, "spc_1", new NewSource(" ", "files", "", 60)))
                .hasMessageContaining("Name");
        assertThat(store.sources).isEmpty();
    }

    @Test
    void onlyEditorsOfTheSpaceSeeAndManageItsSources() {
        assertThatThrownBy(() -> service.create(viewer, "spc_1", new NewSource("x", "files", "", 60)))
                .isInstanceOf(ConnectorException.class).hasMessageContaining("Editor role");
        Source source = service.create(editor, "spc_1", new NewSource("x", "files", "", 60));

        assertThat(service.list(viewer)).isEmpty();
        assertThat(service.list(editor)).extracting(Source::id).containsExactly(source.id());
        assertThatThrownBy(() -> service.get(viewer, source.id())).hasMessageContaining("Editor role");
        assertThatThrownBy(() -> service.get(caller("x"), "src_missing")).hasMessageContaining("not found");
    }

    @Test
    void reEnablingADisabledSourceMakesTheCallerItsOwner() {
        Source source = service.create(editor, "spc_1", new NewSource("x", "files", "", 60));
        store.disable(source.id(), "Owner editor-1 is no longer an editor of spc_1");

        Source enabled = service.change(caller("editor-2"), source.id(), new SourceChange(true, 120));

        assertThat(enabled.enabled()).isTrue();
        assertThat(enabled.ownerId()).isEqualTo("editor-2");
        assertThat(enabled.intervalMinutes()).isEqualTo(120);
        assertThat(enabled.lastError()).isNull();
    }

    @Test
    void syncNowMakesAnEnabledSourceDue() {
        Source source = service.create(editor, "spc_1", new NewSource("x", "files", "", 60));
        store.save(source.syncAt(T0.plusSeconds(3600)));

        assertThat(service.syncNow(editor, source.id()).nextSyncAt()).isEqualTo(T0);

        service.change(editor, source.id(), new SourceChange(false, null));
        assertThatThrownBy(() -> service.syncNow(editor, source.id())).hasMessageContaining("disabled");
    }
}
