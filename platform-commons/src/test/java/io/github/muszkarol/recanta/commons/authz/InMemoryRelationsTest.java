package io.github.muszkarol.recanta.commons.authz;

import static io.github.muszkarol.recanta.commons.authz.RelationTuple.agent;
import static io.github.muszkarol.recanta.commons.authz.RelationTuple.space;
import static io.github.muszkarol.recanta.commons.authz.RelationTuple.user;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class InMemoryRelationsTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-11-23T09:00:00Z"), ZoneOffset.UTC);
    private final InMemoryRelations relations = new InMemoryRelations(clock);

    @Test
    void ownerImpliesStewardEditorAndViewer() {
        relations.write(List.of(RelationTuple.of(user("u1"), "owner", space("spc_1"))));

        assertThat(relations.check(user("u1"), "viewer", space("spc_1"))).isTrue();
        assertThat(relations.check(user("u1"), "steward", space("spc_1"))).isTrue();
        assertThat(relations.check(user("u1"), "auditor", space("spc_1"))).isFalse();
    }

    @Test
    void expiredGrantIsNotConsumer() {
        relations.write(List.of(
                new RelationTuple(agent("bot"), "consumer", space("spc_1"), Instant.parse("2026-12-01T00:00:00Z")),
                new RelationTuple(agent("bot"), "consumer", space("spc_2"), Instant.parse("2026-11-01T00:00:00Z"))));

        assertThat(relations.listObjects(agent("bot"), "consumer", "space")).containsExactly("spc_1");
    }
}
