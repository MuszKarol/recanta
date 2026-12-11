package io.github.muszkarol.recanta.retrieval.application;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.events.GrantChanged;
import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import io.github.muszkarol.recanta.retrieval.domain.Grant;
import io.github.muszkarol.recanta.retrieval.domain.GrantStatus;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class GrantProjectionTest {

    static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");

    final InMemoryRetrieval store = new InMemoryRetrieval();
    final GrantProjection projection = new GrantProjection(store);

    static GrantChanged changed(String status) {
        var snapshot = new GrantChanged.GrantSnapshot(List.of("customer-support"), 2, "PSEUDONYMIZED",
                List.of("bielik-11b"), 8, NOW.plusSeconds(86_400), status, "steward-1", List.of("steward-2", "owner-1"),
                status.equals("EXPIRED") ? "expired" : null, NOW, NOW);
        return new GrantChanged("acme", "grt_1", "support-bot", List.of("spc_docs"), "APPROVED", "approved", NOW,
                snapshot);
    }

    @Test
    void copiesTheTermsTheHotPathReads() {
        assertThat(projection.on(changed("ACTIVE"))).isTrue();

        Grant grant = store.findGrant("acme", "grt_1").orElseThrow();
        assertThat(grant.isActive(NOW)).isTrue();
        assertThat(grant.maxLevel()).isEqualTo(2);
        assertThat(grant.anonymization()).isEqualTo(Anonymization.PSEUDONYMIZED);
        assertThat(grant.allowedModels()).containsExactly("bielik-11b");
        assertThat(grant.approvals()).containsExactly("steward-2", "owner-1");

        projection.on(changed("EXPIRED"));
        assertThat(store.findGrant("acme", "grt_1").orElseThrow().status()).isEqualTo(GrantStatus.EXPIRED);
        assertThat(store.findGrant("acme", "grt_1").orElseThrow().isActive(NOW)).isFalse();
    }

    @Test
    void ignoresEventsWithoutTerms() {
        assertThat(projection.on(new GrantChanged("acme", "grt_2", "bot", List.of("spc_docs"), "REVOKED", "x", NOW)))
                .isFalse();
        assertThat(store.grants).isEmpty();
    }
}
