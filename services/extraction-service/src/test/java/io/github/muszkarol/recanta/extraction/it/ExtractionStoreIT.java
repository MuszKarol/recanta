package io.github.muszkarol.recanta.extraction.it;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.extraction.extract.Extraction;
import io.github.muszkarol.recanta.extraction.extract.ExtractionStore;
import io.github.muszkarol.recanta.extraction.extract.FailureReason;
import java.lang.reflect.Constructor;
import java.net.URI;
import java.time.Instant;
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
class ExtractionStoreIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z");

    static ExtractionStore store;

    @BeforeAll
    static void migrate() throws ReflectiveOperationException {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        Constructor<?> ctor = Class.forName("io.github.muszkarol.recanta.extraction.extract.JdbcExtractionStore")
                .getDeclaredConstructor(JdbcClient.class);
        ctor.setAccessible(true);
        store = (ExtractionStore) ctor.newInstance(JdbcClient.create(ds));
    }

    @Test
    void storesBothOutcomesAndKeepsTheFirst() {
        var ok = new Extraction("acme", "ver_1", "doc_1", "spc_1", Extraction.Status.EXTRACTED,
                URI.create("s3://recanta-text/acme/doc_1/ver_1.txt"), "pl", 1200, true, 3, 2, null, T0);
        store.save(ok);
        store.save(new Extraction("acme", "ver_1", "doc_1", "spc_1", Extraction.Status.FAILED, null, null, 0, false,
                null, 0, FailureReason.NO_TEXT, T0));
        var failed = new Extraction("acme", "ver_2", "doc_1", "spc_1", Extraction.Status.FAILED, null, null, 0, false,
                null, 0, FailureReason.ENCRYPTED, T0);
        store.save(failed);

        assertThat(store.find("acme", "ver_1")).contains(ok);
        assertThat(store.find("acme", "ver_2")).contains(failed);
        assertThat(store.find("globex", "ver_1")).isEmpty();
    }
}
