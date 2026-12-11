package io.github.muszkarol.recanta.commons.tenancy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.ds.PGSimpleDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class TenantRowSecurityIT {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    static PGSimpleDataSource owner;
    static JdbcClient jdbc;

    /** Services connect as the owner of their database, never as a superuser. */
    @BeforeAll
    static void migrate() throws SQLException {
        try (Connection admin = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(),
                POSTGRES.getPassword()); Statement s = admin.createStatement()) {
            s.execute("CREATE ROLE app LOGIN PASSWORD 'app' NOSUPERUSER NOBYPASSRLS");
            s.execute("CREATE DATABASE tenancy OWNER app");
        }
        owner = new PGSimpleDataSource();
        owner.setUrl(POSTGRES.getJdbcUrl().replaceFirst("/[^/?]+(\\?|$)", "/tenancy$1"));
        owner.setUser("app");
        owner.setPassword("app");
        flyway().migrate();
        jdbc = JdbcClient.create(new TenantAwareDataSource(owner));
        for (String tenant : List.of("acme", "globex")) {
            jdbc.sql("INSERT INTO note VALUES (?, ?, ?)").params(tenant, "n_" + tenant, "hello " + tenant).update();
        }
    }

    private static Flyway flyway() {
        return Flyway.configure().dataSource(owner).locations("classpath:db/commons", "classpath:db/tenancy-test")
                .load();
    }

    private static List<String> notes(DataSource ds) {
        return JdbcClient.create(ds).sql("SELECT tenant_id FROM note ORDER BY tenant_id").query(String.class).list();
    }

    @Test
    void aBoundTenantOnlySeesItsOwnRows() {
        try (var _ = TenantScope.bind("acme")) {
            assertThat(notes(new TenantAwareDataSource(owner))).containsExactly("acme");
            assertThat(jdbc.sql("UPDATE note SET body = 'x'").update()).isEqualTo(1);
            assertThat(jdbc.sql("DELETE FROM note WHERE tenant_id = 'globex'").update()).isZero();
        }
        assertThat(notes(new TenantAwareDataSource(owner))).containsExactly("acme", "globex");
    }

    @Test
    void aBoundTenantCannotWriteRowsOfAnother() {
        try (var _ = TenantScope.bind("acme")) {
            assertThatThrownBy(() -> jdbc.sql("INSERT INTO note VALUES ('globex', 'n_x', 'x')").update())
                    .rootCause().hasMessageContaining("row-level security");
            assertThatThrownBy(() -> jdbc.sql("UPDATE note SET tenant_id = 'globex'").update())
                    .rootCause().hasMessageContaining("row-level security");
        }
    }

    @Test
    void aPooledConnectionDropsThePreviousTenant() throws SQLException {
        var single = new SingleConnectionDataSource(owner.getConnection(), true);
        DataSource pooled = new TenantAwareDataSource(single);
        try (var _ = TenantScope.bind("globex")) {
            assertThat(notes(pooled)).containsExactly("globex");
        }
        assertThat(notes(pooled)).containsExactly("acme", "globex");
        single.destroy();
    }

    @Test
    void coversEveryTenantTableAndNothingElse() {
        flyway().migrate();

        var policies = JdbcClient.create(owner).sql("""
                SELECT c.relname || ':' || c.relforcerowsecurity FROM pg_class c
                WHERE c.relrowsecurity AND c.relnamespace = current_schema()::regnamespace ORDER BY 1""")
                .query(String.class).list();
        assertThat(policies).containsExactly("note:true");
        assertThat(JdbcClient.create(owner).sql("SELECT count(*) FROM pg_policy").query(Long.class).single())
                .isEqualTo(1);
    }
}
