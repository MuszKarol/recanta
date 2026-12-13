package io.github.muszkarol.recanta.ingestion.connector;

import static io.github.muszkarol.recanta.commons.authz.RelationTuple.space;
import static io.github.muszkarol.recanta.commons.authz.RelationTuple.user;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorException.Reason;
import io.github.muszkarol.recanta.ingestion.connector.ConnectorProperties.Connection;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/** Sources as editors of a space manage them. Every operation requires the editor role on the source's space. */
public class ConnectorService {

    public record ConnectionView(String name, ConnectorKind kind) {}

    public record NewSource(String name, String connection, String scope, int intervalMinutes) {}

    public record SourceChange(@Nullable Boolean enabled, @Nullable Integer intervalMinutes) {}

    static final int MAX_INTERVAL_MINUTES = 7 * 24 * 60;

    private final SourceStore store;
    private final Map<ConnectorKind, SourceConnector> connectors;
    private final Relations relations;
    private final AuditClient audit;
    private final ConnectorProperties props;
    private final Clock clock;

    public ConnectorService(SourceStore store, List<SourceConnector> connectors, Relations relations,
            AuditClient audit, ConnectorProperties props, Clock clock) {
        this.store = store;
        this.connectors = Map.copyOf(connectors.stream().collect(Collectors.toMap(SourceConnector::kind, c -> c)));
        this.relations = relations;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
    }

    public List<ConnectionView> connections(CallerContext caller) {
        return props.connections().entrySet().stream()
                .filter(e -> e.getValue().allows(caller.tenantId()) && connectors.containsKey(e.getValue().kind()))
                .map(e -> new ConnectionView(e.getKey(), e.getValue().kind()))
                .sorted(Comparator.comparing(ConnectionView::name))
                .toList();
    }

    public Source create(CallerContext caller, String spaceId, NewSource request) {
        String name = request.name().strip();
        if (name.isEmpty() || name.length() > 120) {
            throw new ConnectorException(Reason.INVALID, "Name must have 1 to 120 characters");
        }
        Connection connection = props.connections().get(request.connection());
        SourceConnector connector = connection == null ? null : connectors.get(connection.kind());
        if (connection == null || connector == null || !connection.allows(caller.tenantId())) {
            throw new ConnectorException(Reason.INVALID, "Unknown connection: " + request.connection());
        }
        String scope = request.scope().strip();
        connector.validateScope(connection, scope);
        requireInterval(request.intervalMinutes());
        requireEditor(caller, spaceId);
        Instant now = clock.instant();
        var source = new Source(Ids.newId("src", now), caller.tenantId(), spaceId, name, request.connection(),
                connection.kind(), scope, caller.subjectId(), request.intervalMinutes(), true, now, null, null, null,
                now);
        store.save(source);
        record(caller, "connector.source.created", source, Map.of("connection", source.connection(),
                "scope", scope, "space", spaceId));
        return source;
    }

    public List<Source> list(CallerContext caller) {
        return store.list(caller.tenantId()).stream().filter(s -> isEditor(caller, s.spaceId())).toList();
    }

    public Source get(CallerContext caller, String id) {
        Source source = store.find(caller.tenantId(), id)
                .orElseThrow(() -> new ConnectorException(Reason.NOT_FOUND, "Source not found: " + id));
        requireEditor(caller, source.spaceId());
        return source;
    }

    public Source change(CallerContext caller, String id, SourceChange change) {
        Source source = get(caller, id);
        if (change.intervalMinutes() != null) {
            requireInterval(change.intervalMinutes());
            source = source.withInterval(change.intervalMinutes());
        }
        if (Boolean.TRUE.equals(change.enabled()) && !source.enabled()) {
            source = source.enabled(caller.subjectId(), clock.instant());
            record(caller, "connector.source.enabled", source, Map.of("owner", caller.subjectId()));
        } else if (Boolean.FALSE.equals(change.enabled()) && source.enabled()) {
            source = source.disabled();
            record(caller, "connector.source.disabled", source, Map.of());
        }
        store.save(source);
        return source;
    }

    public Source syncNow(CallerContext caller, String id) {
        Source source = get(caller, id);
        if (!source.enabled()) {
            throw new ConnectorException(Reason.INVALID, "Source is disabled");
        }
        Source due = source.syncAt(clock.instant());
        store.save(due);
        record(caller, "connector.sync.requested", due, Map.of());
        return due;
    }

    public List<SyncRun> runs(CallerContext caller, String id, int limit) {
        Source source = get(caller, id);
        return store.runs(caller.tenantId(), source.id(), Math.clamp(limit, 1, 100));
    }

    private void requireInterval(int minutes) {
        long min = props.minInterval().toMinutes();
        if (minutes < min || minutes > MAX_INTERVAL_MINUTES) {
            throw new ConnectorException(Reason.INVALID,
                    "Interval must be between " + min + " and " + MAX_INTERVAL_MINUTES + " minutes");
        }
    }

    private boolean isEditor(CallerContext caller, String spaceId) {
        return relations.check(user(caller.subjectId()), "editor", space(spaceId));
    }

    private void requireEditor(CallerContext caller, String spaceId) {
        if (!isEditor(caller, spaceId)) {
            throw new ConnectorException(Reason.FORBIDDEN, "Editor role required on " + spaceId);
        }
    }

    private void record(CallerContext caller, String action, Source source, Map<String, String> attributes) {
        audit.record(new AuditEvent(clock.instant(), caller.tenantId(), caller.isDelegated() ? "AGENT" : "USER",
                caller.subjectId(), action, "connector_source", source.id(), "OK", null, attributes));
    }
}
