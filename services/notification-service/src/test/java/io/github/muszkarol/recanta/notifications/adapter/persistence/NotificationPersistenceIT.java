package io.github.muszkarol.recanta.notifications.adapter.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.contracts.model.NotificationChannel;
import io.github.muszkarol.recanta.contracts.model.NotificationKind;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.notifications.domain.Dispatch;
import io.github.muszkarol.recanta.notifications.domain.DispatchStatus;
import io.github.muszkarol.recanta.notifications.domain.Template;
import io.github.muszkarol.recanta.notifications.domain.TemplateStatus;
import io.github.muszkarol.recanta.notifications.domain.TemplateText;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class NotificationPersistenceIT {

    static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");
    static final TemplateText TEXT = new TemplateText("Recall {{recallId}}", "{{reason}} {{readLink}}");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static JdbcClient jdbc;
    static JdbcNotificationStore store;

    @BeforeAll
    static void migrate() {
        var ds = new PGSimpleDataSource();
        ds.setUrl(POSTGRES.getJdbcUrl());
        ds.setUser(POSTGRES.getUsername());
        ds.setPassword(POSTGRES.getPassword());
        Flyway.configure().dataSource(ds).locations("classpath:db/commons", "classpath:db/migration").load().migrate();
        jdbc = JdbcClient.create(ds);
        store = new JdbcNotificationStore(jdbc, JsonMapper.builder().build());
    }

    static Dispatch dispatch(String id, String notificationId, NotificationKind kind, Instant due) {
        return new Dispatch(id, "acme", notificationId, "rcl_1", "anna", kind, RecallType.LEAK, Severity.HIGH,
                Map.of("reason", "Leaked \"PII\""), DispatchStatus.PENDING, null, 0, due, null, T0, null);
    }

    @Test
    void keepsOneApprovedTemplatePerType() {
        Template v1 = Template.draft("tpl_a1", "acme", RecallType.ERROR, store.nextVersion("acme", RecallType.ERROR),
                TEXT, "stefan", T0).approve("oskar", T0);
        store.save(v1);
        Template v2 = Template.draft("tpl_a2", "acme", RecallType.ERROR, store.nextVersion("acme", RecallType.ERROR),
                TEXT, "stefan", T0);
        store.save(v2);

        assertThat(v2.version()).isEqualTo(2);
        assertThatThrownBy(() -> store.save(v2.approve("oskar", T0)))
                .isInstanceOf(DataIntegrityViolationException.class);

        store.save(v1.retire());
        store.save(v2.approve("oskar", T0));
        assertThat(store.approved("acme", RecallType.ERROR)).get().extracting(Template::templateId)
                .isEqualTo("tpl_a2");
        assertThat(store.list("acme")).extracting(Template::status)
                .containsExactly(TemplateStatus.APPROVED, TemplateStatus.RETIRED);
        assertThat(store.find("globex", "tpl_a2")).isEmpty();
    }

    @Test
    void theDatabaseRejectsSelfApproval() {
        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO notification_template VALUES ('tpl_x', 'acme', 'LEAK', 1, 's', 'b', 'APPROVED', 'eve',
                    now(), 'eve', now())
                """).update()).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void dispatchesAreIdempotentLeasedAndFinalOnce() {
        assertThat(store.insert(dispatch("ndp_1", "ntf_1", NotificationKind.INITIAL, T0))).isTrue();
        assertThat(store.insert(dispatch("ndp_2", "ntf_1", NotificationKind.INITIAL, T0))).isFalse();
        assertThat(store.insert(dispatch("ndp_3", "ntf_1", NotificationKind.REMINDER, T0.plusSeconds(3600))))
                .isTrue();
        assertThat(store.insert(dispatch("ndp_c", "ntf_c", NotificationKind.CORRECTION, T0.plusSeconds(7200))))
                .isTrue();

        var claimed = store.claimDue(T0, Duration.ofMinutes(1), 10);
        assertThat(claimed).extracting(Dispatch::dispatchId).containsExactly("ndp_1");
        assertThat(claimed.getFirst().values()).containsEntry("reason", "Leaked \"PII\"");
        assertThat(store.claimDue(T0, Duration.ofMinutes(1), 10)).isEmpty();

        Dispatch sent = claimed.getFirst().sent(NotificationChannel.TEAMS, T0);
        assertThat(store.save(sent)).isTrue();
        assertThat(store.save(sent)).isFalse();
        assertThat(store.forRecall("acme", "rcl_1")).extracting(Dispatch::status, Dispatch::channel)
                .contains(org.assertj.core.groups.Tuple.tuple(DispatchStatus.SENT, NotificationChannel.TEAMS));
        assertThat(store.firstFor("ntf_1")).get().extracting(Dispatch::dispatchId).isEqualTo("ndp_1");
    }

    @Test
    void readsAreRecordedOnce() {
        assertThat(store.isRead("ntf_r")).isFalse();
        assertThat(store.markRead("acme", "ntf_r", T0)).isTrue();
        assertThat(store.markRead("acme", "ntf_r", T0.plusSeconds(5))).isFalse();
        assertThat(store.isRead("ntf_r")).isTrue();
    }
}
