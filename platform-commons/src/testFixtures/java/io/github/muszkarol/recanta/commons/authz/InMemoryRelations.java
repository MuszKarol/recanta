package io.github.muszkarol.recanta.commons.authz;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.stream.Collectors;

/**
 * Test double implementing the space role hierarchy and grant expiry of the OpenFGA model. Like OpenFGA, it
 * refuses to overwrite a tuple with a different condition.
 */
public class InMemoryRelations implements Relations {

    private static final Map<String, List<String>> IMPLIED_BY = Map.of(
            "viewer", List.of("viewer", "editor", "steward", "owner"),
            "editor", List.of("editor", "steward", "owner"),
            "steward", List.of("steward", "owner"));

    private final Set<RelationTuple> tuples = new CopyOnWriteArraySet<>();
    private final Clock clock;

    public InMemoryRelations(Clock clock) {
        this.clock = clock;
    }

    public InMemoryRelations() {
        this(Clock.systemUTC());
    }

    @Override
    public boolean check(String user, String relation, String object) {
        Instant now = clock.instant();
        List<String> accepted = IMPLIED_BY.getOrDefault(relation, List.of(relation));
        return tuples.stream().anyMatch(t -> t.user().equals(user) && t.object().equals(object)
                && accepted.contains(t.relation()) && (t.expiresAt() == null || now.isBefore(t.expiresAt())));
    }

    @Override
    public Set<String> listObjects(String user, String relation, String type) {
        String prefix = type + ":";
        return tuples.stream()
                .map(RelationTuple::object)
                .filter(o -> o.startsWith(prefix))
                .distinct()
                .filter(o -> check(user, relation, o))
                .map(o -> o.substring(prefix.length()))
                .collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public void write(Collection<RelationTuple> newTuples) {
        for (RelationTuple t : newTuples) {
            boolean conflict = tuples.stream().anyMatch(e -> e.user().equals(t.user())
                    && e.relation().equals(t.relation()) && e.object().equals(t.object()) && !e.equals(t));
            if (conflict) {
                throw new IllegalStateException("Tuple exists with a different condition: " + t);
            }
        }
        tuples.addAll(newTuples);
    }

    @Override
    public void delete(Collection<RelationTuple> removed) {
        removed.forEach(r -> tuples.removeIf(t ->
                t.user().equals(r.user()) && t.relation().equals(r.relation()) && t.object().equals(r.object())));
    }

    public Set<RelationTuple> all() {
        return Set.copyOf(tuples);
    }
}
