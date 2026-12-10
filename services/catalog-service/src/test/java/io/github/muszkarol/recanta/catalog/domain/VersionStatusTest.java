package io.github.muszkarol.recanta.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.context.Classification;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class VersionStatusTest {

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");

    private static DocumentVersion version(VersionStatus status) {
        return new DocumentVersion("ver_1", "acme", "doc_1", 1, "a".repeat(64), status, Classification.INTERNAL,
                "u1", T0, T0, null, null);
    }

    @Test
    void onlyPublishedIsRetrievable() {
        for (VersionStatus s : VersionStatus.values()) {
            assertThat(s.isRetrievable()).isEqualTo(s == VersionStatus.PUBLISHED);
        }
    }

    @Test
    void cannotSkipReview() {
        assertThatThrownBy(() -> version(VersionStatus.EXTRACTED).moveTo(VersionStatus.PUBLISHED, T0))
                .isInstanceOf(CatalogException.class)
                .hasMessageContaining("EXTRACTED to PUBLISHED");
    }

    @ParameterizedTest
    @EnumSource(value = VersionStatus.class, names = {"INDEXED", "PUBLISHED", "ARCHIVED", "WITHDRAWN"})
    void usedVersionsCanBeRecalledAndKeepEvidence(VersionStatus status) {
        DocumentVersion recalled = version(status).recall("rcl_1", "ver_2", T0.plusSeconds(60));

        assertThat(recalled.status()).isEqualTo(VersionStatus.RECALLED);
        assertThat(recalled.recallId()).isEqualTo("rcl_1");
        assertThat(recalled.replacementVersionId()).isEqualTo("ver_2");
    }

    @Test
    void recallIsIdempotent() {
        DocumentVersion once = version(VersionStatus.PUBLISHED).recall("rcl_1", null, T0);

        assertThat(once.recall("rcl_2", null, T0)).isSameAs(once);
    }
}
