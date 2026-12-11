package io.github.muszkarol.recanta.cleaning.it;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.cleaning.clean.CleanedVersion;
import io.github.muszkarol.recanta.cleaning.clean.CleaningStore;
import io.github.muszkarol.recanta.cleaning.clean.QualityIssue;
import java.lang.reflect.Constructor;
import java.net.URI;
import java.time.Instant;
import java.util.Set;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class CleaningStoreIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");
    private static final long HASH = 0x8000_1234_5678_9ABCL;

    static CleaningStore store;

    @BeforeAll
    static void migrate() throws ReflectiveOperationException {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        Constructor<?> ctor = Class.forName("io.github.muszkarol.recanta.cleaning.clean.JdbcCleaningStore")
                .getDeclaredConstructor(JdbcClient.class);
        ctor.setAccessible(true);
        store = (CleaningStore) ctor.newInstance(JdbcClient.create(ds));
    }

    private static CleanedVersion version(String tenant, String version, String document, String sha, Long simHash,
            Set<QualityIssue> issues, Instant at) {
        return new CleanedVersion(tenant, version, document, "spc_1", URI.create("s3://recanta-clean/" + version),
                sha, simHash, 90, issues, null, false, at);
    }

    @Test
    void roundTripsVersionsWithAndWithoutFingerprint() {
        var full = version("acme", "ver_rt1", "doc_rt", "a".repeat(64), HASH,
                Set.of(QualityIssue.OCR, QualityIssue.NOISY_TEXT), T0);
        var shortText = version("acme", "ver_rt2", "doc_rt", "b".repeat(64), null, Set.of(), T0);
        store.save(full);
        store.save(shortText);

        assertThat(store.find("acme", "ver_rt1")).contains(full);
        assertThat(store.find("acme", "ver_rt2")).contains(shortText);
        assertThat(store.find("globex", "ver_rt1")).isEmpty();
    }

    @Test
    void findsTheEarliestExactMatchOfAnotherDocument() {
        String sha = "c".repeat(64);
        store.save(version("acme", "ver_e2", "doc_e2", sha, null, Set.of(), T0.plusSeconds(60)));
        store.save(version("acme", "ver_e1", "doc_e1", sha, null, Set.of(), T0));
        store.save(version("globex", "ver_e0", "doc_e0", sha, null, Set.of(), T0.minusSeconds(60)));

        assertThat(store.firstWithHash("acme", sha, "doc_e3")).contains("ver_e1");
        assertThat(store.firstWithHash("acme", sha, "doc_e1")).contains("ver_e2");
    }

    @Test
    void findsCandidatesSharingABand() {
        long near = HASH ^ 0b111L;
        long otherBands = HASH ^ 0x0001_0001_0001_0001L;
        store.save(version("acme", "ver_n1", "doc_n1", "d".repeat(64), near, Set.of(), T0));
        store.save(version("acme", "ver_n2", "doc_n2", "e".repeat(64), otherBands, Set.of(), T0));
        store.save(version("acme", "ver_n3", "doc_n3", "f".repeat(64), HASH, Set.of(), T0));

        assertThat(store.sharingBand("acme", HASH, "doc_n3", 10))
                .extracting(CleaningStore.Candidate::versionId)
                .containsExactly("ver_n1");
    }
}
