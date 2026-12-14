package io.github.muszkarol.recanta.recall.adapter.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.recall.application.port.out.RecallRepository;
import io.github.muszkarol.recanta.recall.domain.Approval;
import io.github.muszkarol.recanta.recall.domain.ApprovalRole;
import io.github.muszkarol.recanta.recall.domain.ExposureLevel;
import io.github.muszkarol.recanta.recall.domain.Notification;
import io.github.muszkarol.recanta.recall.domain.NotificationChannel;
import io.github.muszkarol.recanta.recall.domain.NotificationStatus;
import io.github.muszkarol.recanta.recall.domain.Recall;
import io.github.muszkarol.recanta.recall.domain.RecallScope;
import io.github.muszkarol.recanta.recall.domain.RecallStatus;
import io.github.muszkarol.recanta.recall.domain.Revocation;
import io.github.muszkarol.recanta.recall.domain.RevocationStatus;
import java.time.Instant;
import java.util.List;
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
class RecallPersistenceIT {

    private static final Instant AT = Instant.parse("2026-12-01T10:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17-alpine");

    static JdbcRecallRepository repository;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load()
                .migrate();
        repository = new JdbcRecallRepository(JdbcClient.create(ds), JsonMapper.builder().findAndAddModules().build());
    }

    @Test
    void storesTheRecallLifecycle() {
        Recall recall = Recall.open("rcl_01", "acme", RecallType.LEAK, Severity.CRITICAL, "PESEL in FAQ",
                new RecallScope(List.of("ver_1"), List.of("doc_1"), List.of(), List.of(), AT.minusSeconds(86400), null),
                null, "olga", AT.minusSeconds(3600), AT);
        repository.save(recall);
        Recall approved = recall.assessed("imp_1", "a".repeat(64), List.of("spc_1"), AT)
                .withApproval(new Approval("stefan", ApprovalRole.STEWARD, AT), AT)
                .moveTo(RecallStatus.APPROVED, AT.plusSeconds(60));
        repository.save(approved);

        assertThat(repository.find("acme", "rcl_01")).contains(approved);
        assertThat(repository.find("other", "rcl_01")).isEmpty();
        assertThat(repository.list("acme", RecallStatus.APPROVED, 10)).containsExactly(approved);
        assertThat(repository.list("acme", RecallStatus.CLOSED, 10)).isEmpty();
    }

    @Test
    void pagesRevocationsPerAgentAndTracksNotifications() {
        Recall recall = Recall.open("rcl_02", "acme", RecallType.ERROR, Severity.HIGH, "Wrong period",
                new RecallScope(List.of("ver_2"), List.of(), List.of(), List.of(), null, null), "ver_3", "olga", AT,
                AT);
        repository.save(recall);
        for (String id : List.of("rev_01", "rev_02", "rev_03")) {
            repository.save(new Revocation(id, "acme", "rcl_02", "support-bot", RecallType.ERROR, Severity.HIGH,
                    "doc_" + id, List.of("ver_2"), List.of("chk_1", "chk_2"), "ver_3", AT, AT.plusSeconds(28800),
                    RevocationStatus.ISSUED, null, null));
        }
        repository.save(repository.findRevocation("acme", "rev_01").orElseThrow().acked(5, AT.plusSeconds(60)));

        assertThat(repository.revocationsForAgent("acme", "support-bot", "rev_01", 10))
                .extracting(Revocation::revocationId).containsExactly("rev_02", "rev_03");
        assertThat(repository.findRevocation("acme", "rev_01").orElseThrow().removedCount()).isEqualTo(5);
        assertThat(repository.findRevocation("acme", "rev_02").orElseThrow().removedCount()).isNull();

        var draft = new Notification("ntf_01", "acme", "rcl_02", "anna", "USER", ExposureLevel.DELIVERED,
                List.of("ans_1"), NotificationChannel.EMAIL, "anna@acme.test", NotificationStatus.DRAFT, null, null,
                null);
        repository.save(draft);
        repository.save(draft.with(NotificationStatus.SENT, AT, null, null));

        assertThat(repository.notifications("rcl_02")).extracting(Notification::status)
                .containsExactly(NotificationStatus.SENT);
        assertThat(repository.findNotification("ntf_01").orElseThrow().sentAt()).isEqualTo(AT);
        var approval = new RecallRepository.ApprovedRemediation("acme", "rcl_02", "rmd_1", List.of("ans_1", "ans_9"));
        assertThat(repository.saveApprovedRemediation(approval, AT)).isTrue();
        assertThat(repository.saveApprovedRemediation(approval, AT)).isFalse();
        assertThat(repository.remediationsToSend(10)).containsExactly(approval);
        assertThat(repository.markCorrected(draft, "rmd_1", List.of("ans_1"), AT)).isTrue();
        assertThat(repository.remediationsToSend(10)).isEmpty();
        assertThat(repository.markCorrected(draft, "rmd_1", List.of("ans_1"), AT)).isFalse();
    }
}
