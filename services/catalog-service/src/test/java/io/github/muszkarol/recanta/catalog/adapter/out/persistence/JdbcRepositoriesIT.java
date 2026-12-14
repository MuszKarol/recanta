package io.github.muszkarol.recanta.catalog.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.catalog.application.CatalogReviews;
import io.github.muszkarol.recanta.catalog.application.CurationPipelineService;
import io.github.muszkarol.recanta.catalog.domain.ArtifactType;
import io.github.muszkarol.recanta.catalog.domain.Document;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import io.github.muszkarol.recanta.catalog.domain.KnowledgeSpace;
import io.github.muszkarol.recanta.catalog.domain.ReviewDecision;
import io.github.muszkarol.recanta.catalog.domain.ReviewPolicy;
import io.github.muszkarol.recanta.catalog.domain.ReviewTask;
import io.github.muszkarol.recanta.catalog.domain.VersionCleaning;
import io.github.muszkarol.recanta.catalog.domain.VersionScreening;
import io.github.muszkarol.recanta.catalog.domain.VersionStatus;
import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.contracts.events.DocumentUploaded;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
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
import tools.jackson.databind.json.JsonMapper;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class JdbcRepositoriesIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    private static final Instant T0 = Instant.parse("2026-11-23T09:00:00Z").truncatedTo(ChronoUnit.MILLIS);

    static JdbcClient jdbc;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        jdbc = JdbcClient.create(ds);
    }

    @Test
    void roundTripsSpaceDocumentVersionAndReview() {
        var spaces = new JdbcSpaceRepository(jdbc);
        var documents = new JdbcDocumentRepository(jdbc);
        var reviews = new JdbcReviewTaskRepository(jdbc, JsonMapper.builder().build());

        var space = new KnowledgeSpace("spc_it", "acme", "IT space", "owner-1", Classification.CONFIDENTIAL,
                "pseudonymize", "recursive-800", "bge-m3", 365, new ReviewPolicy(true, Classification.PUBLIC), false,
                T0);
        spaces.save(space);
        spaces.save(space.withFrozen(true));
        documents.save(new Document("doc_it", "acme", "spc_it", "Pricing", "s3://raw/doc_it",
                List.of("pricing", "b2b"), null, T0));
        var version = new DocumentVersion("ver_it", "acme", "doc_it", 1, "b".repeat(64), VersionStatus.IN_REVIEW,
                Classification.CONFIDENTIAL, "editor-1", T0, T0, null, null);
        documents.saveVersion(version);
        var task = new ReviewTask("rvw_it", "acme", "spc_it", "doc_it", "ver_it", "editor-1", 1,
                ReviewTask.Status.OPEN, List.of(), T0, T0.plusSeconds(3600));
        reviews.save(task.decide(new ReviewDecision("steward-1", true, "ok", T0)));

        assertThat(spaces.findSpace("acme", "spc_it")).get().extracting(KnowledgeSpace::frozen).isEqualTo(true);
        assertThat(spaces.findSpace("other-tenant", "spc_it")).isEmpty();
        assertThat(documents.findDocument("acme", "doc_it")).get()
                .extracting(Document::tags).asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.LIST)
                .containsExactly("pricing", "b2b");
        assertThat(documents.findVersions("acme", Set.of("ver_it"))).containsExactly(version);
        assertThat(reviews.findTask("acme", "rvw_it")).get().satisfies(t -> {
            assertThat(t.status()).isEqualTo(ReviewTask.Status.APPROVED);
            assertThat(t.decisions()).hasSize(1);
        });
        assertThat(reviews.findOpen("acme", Set.of("spc_it"))).isEmpty();
    }

    @Test
    void storesAnUploadedVersionWithItsRawArtifact() {
        var spaces = new JdbcSpaceRepository(jdbc);
        var documents = new JdbcDocumentRepository(jdbc);
        var artifacts = new JdbcArtifactRepository(jdbc);
        DomainEventPublisher events = (topic, event) -> { };
        var pipeline = new CurationPipelineService(spaces, documents,
                new JdbcReviewTaskRepository(jdbc, JsonMapper.builder().build()), artifacts, events,
                Clock.fixed(T0, ZoneOffset.UTC), Duration.ofHours(72),
                new CatalogReviews(events, Clock.systemUTC()), false, 50);
        spaces.save(new KnowledgeSpace("spc_up", "acme", "Uploads", "owner-1", Classification.INTERNAL,
                "pseudonymize", "recursive-800", "bge-m3", 365, ReviewPolicy.strict(), false, T0));

        pipeline.onUploaded(new DocumentUploaded("acme", "spc_up", "doc_up", "ver_up", 1, "s3://raw/ver_up",
                "text/plain", "c".repeat(64), "editor-1", T0, "Refund policy", List.of()));

        assertThat(documents.findVersion("acme", "ver_up")).get().extracting(DocumentVersion::status)
                .isEqualTo(VersionStatus.UPLOADED);
        assertThat(artifacts.find("acme", "ver_up", ArtifactType.RAW)).contains("s3://raw/ver_up");

        var screening = new VersionScreening("acme", "ver_up", true, null, Map.of("PERSON", 2, "PHONE", 1),
                "Polityka zwrotów.", List.of("zwroty"), "pl", Classification.CONFIDENTIAL, T0);
        documents.saveScreening(screening);
        documents.saveScreening(screening);
        var failed = new VersionScreening("acme", "ver_up", false, "down", Map.of(), null, List.of(), null, null, T0);

        assertThat(documents.findScreenings("acme", List.of("ver_up"))).containsExactly(screening);
        documents.saveScreening(failed);
        assertThat(documents.findScreenings("acme", List.of("ver_up"))).containsExactly(failed);

        var cleaning = new VersionCleaning("acme", "ver_up", 42, List.of("NOISY_TEXT", "TOO_SHORT"), "ver_other",
                false, T0);
        documents.saveCleaning(cleaning);
        documents.saveCleaning(cleaning);
        assertThat(documents.findCleaning("acme", "ver_up")).contains(cleaning);
        assertThat(documents.findCleanings("acme", List.of("ver_up", "ver_none"))).containsExactly(cleaning);
        assertThat(documents.findCleaning("globex", "ver_up")).isEmpty();
    }
}
